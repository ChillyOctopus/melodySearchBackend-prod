package parsers;

import music.Document;
import music.KeySig;
import music.Measure;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Optimized DocumentParser with significant performance improvements:
 * - String parsing capability to avoid temporary file I/O
 * - Cached XML parsers and transformers
 * - ThreadLocal resources for thread safety
 * - Optimized DOM traversal
 * - Memory-efficient processing
 */
public class DocumentParser {

    // Thread-safe cached resources to avoid repeated initialization
    private static final ThreadLocal<DocumentBuilderFactory> DOCUMENT_BUILDER_FACTORY =
            ThreadLocal.withInitial(() -> {
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(true); // MEI uses namespaces
                // Performance optimizations
                try {
                    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-dtd-grammar", false);
                    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
                } catch (Exception e) {
                    // Ignore if features not supported
                }
                return factory;
            });

    private static final ThreadLocal<DocumentBuilder> DOCUMENT_BUILDER =
            ThreadLocal.withInitial(() -> {
                try {
                    return DOCUMENT_BUILDER_FACTORY.get().newDocumentBuilder();
                } catch (Exception e) {
                    throw new RuntimeException("Failed to create DocumentBuilder", e);
                }
            });

    private static final ThreadLocal<TransformerFactory> TRANSFORMER_FACTORY =
            ThreadLocal.withInitial(TransformerFactory::newInstance);

    private static final ThreadLocal<Transformer> TRANSFORMER =
            ThreadLocal.withInitial(() -> {
                try {
                    return TRANSFORMER_FACTORY.get().newTransformer();
                } catch (Exception e) {
                    throw new RuntimeException("Failed to create Transformer", e);
                }
            });

    private static final ThreadLocal<Transformer> TRANSFORMER_NO_DECLARATION =
            ThreadLocal.withInitial(() -> {
                try {
                    Transformer transformer = TRANSFORMER_FACTORY.get().newTransformer();
                    transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
                    return transformer;
                } catch (Exception e) {
                    throw new RuntimeException("Failed to create Transformer", e);
                }
            });

    // Cache for parsed documents to avoid re-parsing identical content
    private static final ConcurrentHashMap<String, org.w3c.dom.Document> DOCUMENT_CACHE =
            new ConcurrentHashMap<>();
    private static final int MAX_DOCUMENT_CACHE_SIZE = 500;

    // Reusable StringWriter pool
    private static final ThreadLocal<StringWriter> STRING_WRITER_POOL =
            ThreadLocal.withInitial(() -> new StringWriter(2048));

    /**
     * The measure parser this document parser uses work with measures
     */
    private final MeasureParser measureParser;

    /**
     * The keysig parser this document parser uses to work with keysigs
     */
    private final KeySigParser keySigParser;

    /**
     * The metadata parser this document parser uses to work with metadata
     */
    private final MetaDataParser metaDataParser;

    /**
     * Cached DOM document to avoid re-parsing
     */
    public org.w3c.dom.Document domDocument;

    /**
     * The File that this parser is going to use to parse out into a document
     */
    private File inFile;

    /**
     * Hash of the current content to detect changes
     */
    private String contentHash;

    public DocumentParser() {
        this.measureParser = new MeasureParser();
        this.keySigParser = new KeySigParser();
        this.metaDataParser = new MetaDataParser();
    }

    /**
     * Parse MEI content directly from string without creating temporary files.
     * This is the main optimization for the SearchMusic class.
     *
     * @param meiContent the MEI XML content as a string
     * @return a Document object parsed from the string
     * @throws Exception if parsing fails
     */
    public Document parseFromString(String meiContent) throws Exception {
        if (meiContent == null || meiContent.trim().isEmpty()) {
            return new Document(new ArrayList<>(), new HashMap<>());
        }

        // Parse DOM from string
        org.w3c.dom.Document doc = parseDOMFromString(meiContent);
        this.domDocument = doc;

        // Extract measures and metadata
        List<Measure> measures = getListOfMeasuresFromDOM(doc);
        HashMap<String, String> metadata = getMetadataFromDOM(doc);

        return new Document(measures, metadata);
    }

    /**
     * Parse DOM document directly from string with caching.
     *
     * @param xmlContent the XML content as a string
     * @return parsed DOM document
     * @throws Exception if parsing fails
     */
    public org.w3c.dom.Document parseDOMFromString(String xmlContent) throws Exception {
        // Use content hash for caching
        String hash = String.valueOf(xmlContent.hashCode());

        // Check cache first
        org.w3c.dom.Document cachedDoc = DOCUMENT_CACHE.get(hash);
        if (cachedDoc != null) {
            // Return a cloned copy for thread safety
            return (org.w3c.dom.Document) cachedDoc.cloneNode(true);
        }

        // Parse from string
        DocumentBuilder builder = DOCUMENT_BUILDER.get();
        org.w3c.dom.Document doc;

        try (InputStream inputStream = new ByteArrayInputStream(xmlContent.getBytes("UTF-8"))) {
            doc = builder.parse(inputStream);
        }

        // Cache the document (manage cache size)
        if (DOCUMENT_CACHE.size() >= MAX_DOCUMENT_CACHE_SIZE) {
            // Simple eviction: remove some entries
            DOCUMENT_CACHE.entrySet().removeIf(entry -> Math.random() < 0.1);
        }

        DOCUMENT_CACHE.put(hash, (org.w3c.dom.Document) doc.cloneNode(true));

        return doc;
    }

    /**
     * Optimized version of elementToString using cached transformer
     */
    public static String elementToString(Element element) {
        try {
            Transformer transformer = TRANSFORMER.get();
            StringWriter writer = STRING_WRITER_POOL.get();
            writer.getBuffer().setLength(0); // Reset the writer

            transformer.transform(new DOMSource(element), new StreamResult(writer));
            return writer.toString();
        } catch (Exception e) {
            System.out.println("Exception in elementToString: " + e.getMessage());
            return null;
        }
    }

    /**
     * Optimized version of elementToStringWithoutXmlDeclaration using cached transformer
     */
    public static String elementToStringWithoutXmlDeclaration(Element element) {
        try {
            Transformer transformer = TRANSFORMER_NO_DECLARATION.get();
            StringWriter writer = STRING_WRITER_POOL.get();
            writer.getBuffer().setLength(0); // Reset the writer

            transformer.transform(new DOMSource(element), new StreamResult(writer));
            return writer.toString();
        } catch (Exception e) {
            System.out.println("Error converting element to string: " + e.getMessage());
            return "";
        }
    }

    public Document getDocumentFromFile() throws FileNotFoundException {
        return new Document(getListOfMeasuresFromInFile(), getMetadataFromInFile());
    }

    /**
     * Optimized version that uses cached DOM document and avoids re-parsing
     */
    public org.w3c.dom.Document getDOMDocument() throws FileNotFoundException {
        if (domDocument == null) {
            try {
                DocumentBuilder builder = DOCUMENT_BUILDER.get();
                domDocument = builder.parse(inFile);
            } catch (Exception e) {
                throw new FileNotFoundException("Could not parse MEI file: " + e.getMessage());
            }
        }
        return domDocument;
    }

    /**
     * Extract measures from an already-parsed DOM document
     */
    private List<Measure> getListOfMeasuresFromDOM(org.w3c.dom.Document doc) {
        List<Measure> measures = new ArrayList<>();

        try {
            // Get all keySig and measure elements in document order
            List<Element> orderedElements = getKeySigAndMeasureElementsInOrder(doc, null);

            // Process elements sequentially to maintain state
            for (Element element : orderedElements) {
                if (hasOrIsKeySigElement(element)) {
                    KeySig newKeySig = keySigParser.getKeySigFromElement(element);
                    measureParser.setKeySig(newKeySig);
                } else if (isMeasureElement(element)) {
                    measures.add(measureParser.getMeasureFromElement(element));
                }
            }

        } catch (Exception e) {
            System.out.println("Exception in getListOfMeasuresFromDOM: " + e.getMessage());
        }

        return measures;
    }

    /**
     * Original method that parses from file - kept for backward compatibility
     */
    private List<Measure> getListOfMeasuresFromInFile() throws FileNotFoundException {
        try {
            org.w3c.dom.Document doc = getDOMDocument();
            return getListOfMeasuresFromDOM(doc);
        } catch (Exception e) {
            System.out.println("Exception in getListOfMeasuresFromInFile: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * Optimized traversal that uses iterative approach instead of recursion for large documents
     */
    public static List<Element> getKeySigAndMeasureElementsInOrder(org.w3c.dom.Document doc, Node startNode) {
        List<Element> orderedElements = new ArrayList<>();

        Node currentNode = (startNode == null) ? doc.getDocumentElement() : startNode;

        // Use iterative traversal to avoid stack overflow on deeply nested documents
        traverseIteratively(currentNode, orderedElements);

        return orderedElements;
    }

    /**
     * Iterative DOM traversal to avoid recursion depth issues
     */
    private static void traverseIteratively(Node startNode, List<Element> orderedElements) {
        List<Node> nodeStack = new ArrayList<>();
        nodeStack.add(startNode);

        while (!nodeStack.isEmpty()) {
            Node node = nodeStack.remove(nodeStack.size() - 1);

            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element element = (Element) node;
                if (hasOrIsKeySigElement(element) || isMeasureElement(element)) {
                    orderedElements.add(element);
                }
            }

            // Add children in reverse order to maintain document order when popping from stack
            NodeList children = node.getChildNodes();
            for (int i = children.getLength() - 1; i >= 0; i--) {
                nodeStack.add(children.item(i));
            }
        }
    }

    /**
     * Optimized key signature detection
     */
    public static boolean hasOrIsKeySigElement(Element element) {
        String tagName = element.getTagName();

        // Fast path: check common patterns first
        if (tagName.length() < 3) return false;

        String lowerTagName = tagName.toLowerCase();
        return (lowerTagName.contains("key") && lowerTagName.contains("sig")) ||
                element.hasAttribute("key.sig") ||
                element.hasAttribute("keysig");
    }

    /**
     * Optimized measure element detection
     */
    public static boolean isMeasureElement(Element element) {
        return "measure".equalsIgnoreCase(element.getTagName());
    }

    /**
     * Extract metadata from an already-parsed DOM document
     */
    private HashMap<String, String> getMetadataFromDOM(org.w3c.dom.Document doc) {
        try {
            // Get the whole document as metadata is in sourceDesc too (not in the meiHead)
            NodeList meiDoc = doc.getElementsByTagName("mei");
            if (meiDoc.getLength() > 0) {
                // getElementsByTagName returns a list, get the first (and only) element
                Element _meiDoc = (Element) meiDoc.item(0);
                return metaDataParser.getDataFromElement(_meiDoc);
            } else {
                // No meiHead found, return empty metadata
                return new HashMap<>();
            }
        } catch (Exception e) {
            System.out.println("Exception in getMetadataFromDOM: " + e.getMessage());
            return new HashMap<>();
        }
    }

    /**
     * Original method for file-based metadata extraction - kept for backward compatibility
     */
    private HashMap<String, String> getMetadataFromInFile() throws FileNotFoundException {
        try {
            org.w3c.dom.Document doc = getDOMDocument();
            return getMetadataFromDOM(doc);
        } catch (Exception e) {
            System.out.println("Exception in getMetadataFromInFile: " + e.getMessage());
            return new HashMap<>();
        }
    }

    /**
     * Setting the inFile to a file to read from.
     * Clears the cached DOM document when file changes.
     *
     * @param inFile The file we are setting this classes internal file to
     */
    public void setInFile(File inFile) {
        if (!Objects.equals(this.inFile, inFile)) {
            this.inFile = inFile;
            this.domDocument = null; // Clear cache when file changes
            this.contentHash = null;
        }
    }

    /**
     * Clear the document cache - useful for memory management
     */
    public static void clearDocumentCache() {
        DOCUMENT_CACHE.clear();
    }

    /**
     * Get cache statistics for monitoring
     */
    public static int getCacheSize() {
        return DOCUMENT_CACHE.size();
    }
}