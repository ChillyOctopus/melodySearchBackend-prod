package parsers;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.FileInputStream;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.*;

/**
 * This class parses out all the metadata from an MEI string. It uses a static final hashmap of the tags we are searching for.
 */
public class MetaDataParser {

    private static Map<String, TagSpecConfig> META_TAGS;

    static {
        try (InputStream fs = MetaDataParser.class.getResourceAsStream("/txtFiles/tagMapping.json")) {
            if (fs == null) throw new RuntimeException("tagMapping.json not found on classpath");
            ObjectMapper mapper = new ObjectMapper();
            META_TAGS = mapper.readValue(fs, new TypeReference<>() {});
            System.out.println("MetaTags: " + META_TAGS);
        } catch (Exception e) {
            throw new RuntimeException("Failed to load meta-meta-data", e);
        }
    }

    /**
     * Parses metadata content from the given MEI element by extracting text within configured metadata tags.
     * The returned map associates Elasticsearch field keys with the concatenated, lowercased text contents found inside those tags.
     * Some fields are combined post-parsing to produce consolidated entries like {@code titles} and {@code keywords}.
     *
     * @param element the MEI XML chunk containing metadata tags and values
     * @return a HashMap mapping metadata field keys to their extracted string values, or {@code null} if no data found
     */
    public HashMap<String, String> getDataFromElement(Element element) {
//        System.out.println("(getDataFromEl): "+DocumentParser.elementToString(element));
        HashMap<String, String> metadata = new HashMap<>();

        for (Map.Entry<String, TagSpecConfig> entry : META_TAGS.entrySet()) {
            TagSpecConfig spec = entry.getValue();

            List<String> values = getTextContentForTag(spec, element);

            if (!values.isEmpty()) {
                String input_me = String.join(" ", values).toLowerCase();
                for (String k : spec.getKeywordWordSearch()) {
                    if (metadata.get(k) == null) {
                        metadata.put(k, input_me);
                    } else {
                        String modified = metadata.get(k) + " " + input_me;
                        metadata.replace(k, modified);
                    }
                }
            }
        }

        return metadata;
    }

    /**
     * Extracts the trimmed text content of all {@link Element} nodes under the given {@code root}
     * that match a tag specification defined by {@link TagSpecConfig}. This includes an optional attribute
     * name and value filter, where only elements with matching attribute values are considered.
     *
     * <p>For each matching element, its text content is retrieved via {@link Element#getTextContent()},
     * trimmed, and included in the result list if non-empty.</p>
     *
     * @param spec the {@link TagSpecConfig} defining the tag name and optional attribute filter
     * @param root the root {@link Element} under which to search for matching elements
     * @return a list of non-empty, trimmed text contents of matching elements
     */
    private List<String> getTextContentForTag(TagSpecConfig spec, Element root) {
        Set<String> result = new HashSet<>();
        NodeList elements = root.getElementsByTagName(spec.getTagName());

        for (int i = 0; i < elements.getLength(); i++) {
            Element elem = (Element) elements.item(i);

            if (spec.getType() != null) {
                String attrVal = elem.getAttribute("type");
                if (!spec.getType().equals(attrVal)) {
                    continue; // skip non-matching attributes
                }
            }

            String text = elem.getTextContent().trim();
            if (!text.isEmpty()) {
                result.add(Normalizer.normalize(text, Normalizer.Form.NFC));
            }
        }

        return result.stream().toList();
    }
}

