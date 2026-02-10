package serverCode.Services;

import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import music.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import parsers.DocumentParser;
import serverCode.Requests.ReqSearchMusic;
import serverCode.Responses.ResSearchMusic;
import workers.ElasticProcessor;
import workers.Indexer;
import workers.Record;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static parsers.DocumentParser.elementToStringWithoutXmlDeclaration;

public class SearchMusic extends BASE_SERVICE {

    private static final ExecutorService EXECUTOR_SERVICE = Executors.newFixedThreadPool(Math.min(4, Runtime.getRuntime().availableProcessors()));

    // Pre-compiled regex patterns
    private static final Pattern EM_TAG_PATTERN = Pattern.compile("<em>(.*?)</em>");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");

    // Object pools for reusable components
    private static final ThreadLocal<StringBuilder> STRING_BUILDER_POOL =
            ThreadLocal.withInitial(() -> new StringBuilder(1024));

    private static final ThreadLocal<DocumentBuilder> DOM_BUILDER_POOL =
            ThreadLocal.withInitial(() -> {
                try {
                    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                    factory.setNamespaceAware(true);
                    // Performance optimizations
                    factory.setValidating(false);
                    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
                    factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
                    factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
                    return factory.newDocumentBuilder();
                } catch (Exception e) {
                    throw new RuntimeException("Failed to create DocumentBuilder", e);
                }
            });

    // Batch size for parallel processing
    private static final int BATCH_SIZE = 15;

    /**
     * Search with reduced allocations
     */
    public ResSearchMusic search(ReqSearchMusic request) throws IOException {

        String intervalString = convertIntervalsToString(request.getMeiChunk());

        ElasticProcessor elasticProcessor = new ElasticProcessor();
        SearchResponse<Record> searchResponse;

        try {
            searchResponse = elasticProcessor.advancedPhraseQuery(
                    intervalString,
                    request.getAndMap(),
                    request.getOrMap(),
                    request.getNotMap(),
                    0,
                    "fvh",
                    0.0,
                    request.getFrom()  // Reduced result set size
            );

            return getPartials(searchResponse);
        } catch (ElasticsearchException ex) {
            return new ResSearchMusic(ex.getMessage(), false, null, 0);
        }
    }

    /**
     * Direct string parsing without temp files for less I/O overhead
     */
    private String convertIntervalsToString(String meiChunk) throws IOException {
        try {
            DocumentParser documentParser = new DocumentParser();
            Document parsedDocument = documentParser.parseFromString(meiChunk);
            return convertIntervalsToString(parsedDocument.getIntervalRep());
        } catch (Exception e) {
            throw new IOException("Failed to parse MEI content", e);
        }
    }

    /**
     * Interval string conversion with pre-allocated buffer
     */
    private String convertIntervalsToString(int[] intervals) {
        if (intervals.length == 0) return "";

        StringBuilder sb = STRING_BUILDER_POOL.get();
        sb.setLength(0);

        // Pre-estimate capacity to avoid reallocation
        int estimatedSize = intervals.length * 4;
        sb.ensureCapacity(estimatedSize);

        for (int i = 0; i < intervals.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(intervals[i]);
        }

        return sb.toString();
    }

    /**
     * Batch processing with streaming
     */
    public ResSearchMusic getPartials(SearchResponse<Record> searchResponse) {

        List<Hit<Record>> records = searchResponse.hits().hits();

        // Group records by file to minimize database calls
        Map<String, List<Hit<Record>>> recordsByFile = records.stream()
                .collect(Collectors.groupingBy(r -> r.source().getName()));

        // Process in batches to control memory usage
        List<CompletableFuture<List<ResSearchMusic.SearchResponse>>> batchFutures = new ArrayList<>();

        List<String> fileNames = new ArrayList<>(recordsByFile.keySet());
        for (int i = 0; i < fileNames.size(); i += BATCH_SIZE) {
            int endIndex = Math.min(i + BATCH_SIZE, fileNames.size());
            List<String> batch = fileNames.subList(i, endIndex);

            CompletableFuture<List<ResSearchMusic.SearchResponse>> batchFuture =
                    CompletableFuture.supplyAsync(() -> processBatch(batch, recordsByFile), EXECUTOR_SERVICE);
            batchFutures.add(batchFuture);
        }

        // Collect all results
        List<ResSearchMusic.SearchResponse> allResults = batchFutures.stream()
                .map(CompletableFuture::join)
                .flatMap(List::stream)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        return new ResSearchMusic(null, true, allResults, searchResponse.hits().total().value());
    }

    /**
     * Process a batch of files with optimized database access
     */
    private List<ResSearchMusic.SearchResponse> processBatch(List<String> fileNames,
                                                             Map<String, List<Hit<Record>>> recordsByFile) {
        // Single database call for the batch
        Map<String, String> fileContentMap = Indexer.getFilesByNames(fileNames);

        return fileNames.stream()
                .flatMap(fileName -> {
                    String fileContent = Normalizer.normalize(fileContentMap.get(fileName), Normalizer.Form.NFC);
                    if (fileContent == null) return Stream.empty();

                    return recordsByFile.get(fileName).stream()
                            .map(record -> getSearchResponse(record, fileContent));
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * In-memory DOM parsing without file I/O
     */
    public ResSearchMusic.SearchResponse getSearchResponse(Hit<Record> record, String fileContent) {
        List<Integer> startMeasures = new ArrayList<>();
        List<Integer> endMeasures = new ArrayList<>();

        getHighlightMeasures(record.source(), record.highlight(), startMeasures, endMeasures);

        try {
            String fileName = record.source().getName();
            org.w3c.dom.Document domDocument = getDOMDocument(fileName, fileContent);

            if (domDocument == null) {
                throw new Exception("Failed to parse DOM document for: " + fileName);
            }

            optimizeSectionElements(domDocument);

            List<String> extractedSegments = extractMeasureSegments(domDocument, startMeasures, endMeasures);
            String meiSkeleton = extractMeiSkeleton(domDocument);

            return new ResSearchMusic.SearchResponse(
                    extractedSegments,
                    meiSkeleton,
                    fileName,
                    record.source().getMei_metadata()
            );

        } catch (Exception e) {
            System.err.println("Error processing record " + record.source().getName() + ": " + e.getMessage());
            return new ResSearchMusic.SearchResponse(
                    null,
                    e.getMessage(),
                    record.source().getName(),
                    record.source().getMei_metadata()
            );
        }
    }

    /**
     * In-memory DOM parsing without any file I/O
     */
    private org.w3c.dom.Document getDOMDocument(String fileName, String fileContent) {

        try {
            // Parse directly from string, no temp files
            DocumentBuilder builder = DOM_BUILDER_POOL.get();
            builder.reset(); // Reuse the builder

            // Parse directly from byte array input stream
            ByteArrayInputStream inputStream = new ByteArrayInputStream(
                    fileContent.getBytes(StandardCharsets.UTF_8)
            );

            return builder.parse(inputStream);

        } catch (Exception e) {
            System.err.println("Failed to parse DOM for " + fileName + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * Check if document modification is needed
     */
    private boolean requiresModification(org.w3c.dom.Document doc) {
        NodeList sections = doc.getElementsByTagName("section");
        return sections.getLength() > 1;
    }

    /**
     * Section processing with early termination
     */
    private void optimizeSectionElements(org.w3c.dom.Document domDocument) {
        NodeList sectionElements = domDocument.getElementsByTagName("section");
        if (sectionElements.getLength() <= 1) return;

        // Remove sections in reverse order for better performance
        for (int i = sectionElements.getLength() - 1; i >= 1; i--) {
            Node section = sectionElements.item(i);
            section.getParentNode().removeChild(section);
        }
    }

    /**
     * Pre-allocated arrays for better performance
     */
    public static void getHighlightMeasures(Record source, Map<String, List<String>> highlight,
                                            List<Integer> start, List<Integer> end) {

        List<Byte> intervalSequence = parseByteList(source.getIntervals_text());
        List<Integer> measureMap = parseIntegerList(source.getMeasure_map());
        List<List<Byte>> highlightPatterns = getBytesFromHighlight(String.valueOf(highlight));

        List<List<Integer>> beginEndMeasures = getMeasuresOfAllPatterns(highlightPatterns, intervalSequence, measureMap);

        if (beginEndMeasures.isEmpty()) {
            System.out.println(source.getName()+" has no begin and ending measures, adding first three");
            start.add(0);
            end.add(2);
            return;
        }

        System.out.println(source.getName()+" begin and end measures: "+beginEndMeasures);
        beginEndMeasures.forEach(measureRange -> {
            start.add(measureRange.get(0));
            end.add(measureRange.get(1));
        });

        Collections.sort(start);
        Collections.sort(end);
    }

    /**
     * Parsing with pre-allocated arrays
     */
    public static List<Byte> parseByteList(String byteString) {
        if (byteString == null || byteString.isEmpty()) {
            return new ArrayList<>(0);
        }

        String[] tokens = WHITESPACE_PATTERN.split(byteString.trim());
        List<Byte> byteList = new ArrayList<>(tokens.length);

        for (String token : tokens) {
            try {
                byteList.add(Byte.parseByte(token));
            } catch (NumberFormatException e) {
                // Eat the exception for now
            }
        }
        return byteList;
    }

    /**
     * Integer parsing
     */
    public static List<Integer> parseIntegerList(String str) {
        if (str == null || str.isEmpty()) {
            return new ArrayList<>(0);
        }

        String[] tokens = WHITESPACE_PATTERN.split(str.trim());
        List<Integer> integers = new ArrayList<>(tokens.length);

        for (String token : tokens) {
            try {
                integers.add(Integer.parseInt(token));
            } catch (NumberFormatException e) {
                // Skip invalid tokens
            }
        }
        return integers;
    }


    /**
     * Highlight pattern extraction using regex
     */
    public static List<List<Byte>> getBytesFromHighlight(String clumpedHighlight) {
        List<String> highlightedSegments = extractEmphasizedSegments(clumpedHighlight);
        return highlightedSegments.stream()
                .map(SearchMusic::parseByteList)
                .collect(Collectors.toList());
    }

    /**
     * Emphasized segments extraction using compiled regex
     */
    public static List<String> extractEmphasizedSegments(String text) {
        if (text == null || text.isEmpty()) return new ArrayList<>();

        List<String> result = new ArrayList<>();
        Matcher matcher = EM_TAG_PATTERN.matcher(text);

        while (matcher.find()) {
            result.add(matcher.group(1));
        }

        return result;
    }

    /**
     * Pattern matching with improved algorithms
     */
    public static List<List<Integer>> getMeasuresOfAllPatterns(
            List<List<Byte>> highlightPatterns,
            List<Byte> allIntervals,
            List<Integer> measureNumbers) {

        if (highlightPatterns.isEmpty()) return new ArrayList<>();

        List<List<Integer>> matchedMeasureRanges = new ArrayList<>();

        // Convert to array for faster access
        byte[] intervalArray = new byte[allIntervals.size()];
        for (int i = 0; i < allIntervals.size(); i++) {
            intervalArray[i] = allIntervals.get(i);
        }

        for (List<Byte> pattern : highlightPatterns) {
            byte[] patternArray = new byte[pattern.size()];
            for (int i = 0; i < pattern.size(); i++) {
                patternArray[i] = pattern.get(i);
            }
            List<Integer> positions = findSubsequencePositions(intervalArray, patternArray);

            for (int pos : positions) {
                if (pos + pattern.size() < measureNumbers.size()) {
                    matchedMeasureRanges.add(Arrays.asList(
                            measureNumbers.get(pos),
                            measureNumbers.get(pos + pattern.size())
                    ));
                }
            }
        }

        return mergeIntervals(matchedMeasureRanges);
    }

    /**
     * Subsequence finding using KMP algorithm for better performance
     */
    public static List<Integer> findSubsequencePositions(byte[] text, byte[] pattern) {
        List<Integer> positions = new ArrayList<>();
        if (pattern.length == 0) return positions;

        // Use KMP algorithm for efficient pattern matching
        int[] lps = computeLPSArray(pattern);
        int i = 0, j = 0;

        while (i < text.length) {
            if (pattern[j] == text[i]) {
                i++;
                j++;
            }

            if (j == pattern.length) {
                positions.add(i - j);
                j = lps[j - 1];
            } else if (i < text.length && pattern[j] != text[i]) {
                if (j != 0) {
                    j = lps[j - 1];
                } else {
                    i++;
                }
            }
        }

        return positions;
    }

    /**
     * Compute LPS (Longest Proper Prefix which is also Suffix) array for KMP algorithm
     */
    private static int[] computeLPSArray(byte[] pattern) {
        int[] lps = new int[pattern.length];
        int len = 0;
        int i = 1;

        while (i < pattern.length) {
            if (pattern[i] == pattern[len]) {
                len++;
                lps[i] = len;
                i++;
            } else {
                if (len != 0) {
                    len = lps[len - 1];
                } else {
                    lps[i] = 0;
                    i++;
                }
            }
        }

        return lps;
    }

    /**
     * Interval merging
     */
    public static List<List<Integer>> mergeIntervals(List<List<Integer>> intervals) {
        if (intervals == null || intervals.isEmpty()) {
            return new ArrayList<>();
        }

        // Sort by start time
        intervals.sort(Comparator.comparingInt(interval -> interval.get(0)));

        List<List<Integer>> merged = new ArrayList<>();
        List<Integer> current = new ArrayList<>(intervals.get(0));

        for (int i = 1; i < intervals.size(); i++) {
            List<Integer> next = intervals.get(i);

            if (current.get(1) >= next.get(0) - 1) {
                current.set(1, Math.max(current.get(1), next.get(1)));
            } else {
                merged.add(current);
                current = new ArrayList<>(next);
            }
        }

        merged.add(current);
        return merged;
    }

    /**
     * Measure segment extraction
     */
    private List<String> extractMeasureSegments(org.w3c.dom.Document doc,
                                                List<Integer> startMeasures,
                                                List<Integer> endMeasures) {

        List<String> segments = new ArrayList<>(startMeasures.size());

        try {
            NodeList nodeList = doc.getElementsByTagName("section");
            if (nodeList.getLength() == 0) {
                throw new Exception("No 'section' elements found");
            }

            List<Element> orderedElements = DocumentParser.getKeySigAndMeasureElementsInOrder(doc, nodeList.item(0));

            for (int segmentIndex = 0; segmentIndex < startMeasures.size(); segmentIndex++) {
                int startMeasure = startMeasures.get(segmentIndex);
                int endMeasure = endMeasures.get(segmentIndex);

                StringBuilder segmentBuilder = new StringBuilder();

                Element relevantKeySig = findRelevantKeySigForSegment(orderedElements, startMeasure);
                if (relevantKeySig != null) {
                    segmentBuilder.append(elementToStringWithoutXmlDeclaration(relevantKeySig)).append("\n");
                }

                int currentMeasureIndex = 0;
                for (Element element : orderedElements) {
                    if (DocumentParser.isMeasureElement(element)) {
                        if (currentMeasureIndex >= startMeasure && currentMeasureIndex <= endMeasure) {
                            segmentBuilder.append(elementToStringWithoutXmlDeclaration(element)).append("\n");
                        }
                        currentMeasureIndex++;

                        if (currentMeasureIndex > endMeasure) break;
                    }
                }

                segments.add(segmentBuilder.toString());
            }

        } catch (Exception e) {
            System.out.println("Error extracting measure segments: " + e.getMessage());
        }

        return segments;
    }

    /**
     * MEI skeleton extraction
     */
    private String extractMeiSkeleton(org.w3c.dom.Document doc) {
        try {
            Element firstSection = (Element) doc.getElementsByTagName("section").item(0);

            // More efficient child removal
            while (firstSection.hasChildNodes()) {
                firstSection.removeChild(firstSection.getFirstChild());
            }

            return elementToStringWithoutXmlDeclaration(doc.getDocumentElement());

        } catch (Exception e) {
            System.out.println("Error extracting MEI skeleton: " + e.getMessage());
            return "";
        }
    }

    /**
     * Find relevant key signature
     */
    private Element findRelevantKeySigForSegment(List<Element> orderedElements, int startMeasure) {
        Element lastKeySigBeforeSegment = null;
        int measureIndex = 0;

        for (Element element : orderedElements) {
            if (measureIndex >= startMeasure) break;
            if (DocumentParser.hasOrIsKeySigElement(element)) {
                lastKeySigBeforeSegment = element;
            } else if (DocumentParser.isMeasureElement(element)) {
                measureIndex++;
            }
        }
        return lastKeySigBeforeSegment;
    }

    public void shutdown() {
        EXECUTOR_SERVICE.shutdown();
        try {
            if (!EXECUTOR_SERVICE.awaitTermination(60, TimeUnit.SECONDS)) {
                EXECUTOR_SERVICE.shutdownNow();
            }
        } catch (InterruptedException e) {
            EXECUTOR_SERVICE.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}