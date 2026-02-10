package parsers;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonProperty;

public class TagSpecConfig {

    // default constructor required by Jackson
    public TagSpecConfig() {}

    @JsonProperty("spreadsheet_col_name")
    private String spreadsheetColName;

    @JsonProperty("tag_name")
    private String tagName;

    @JsonProperty("parent_tag_name")
    private String parentTagName;

    @JsonProperty("type")
    private String type;

    @JsonProperty("display_name")
    private String displayName;

    @JsonProperty("display_order")
    private String displayOrder;

    @JsonProperty("keyword_word_search")
    private List<String> keywordWordSearch;

    public String getSpreadsheetColName() {
        return spreadsheetColName;
    }

    public void setSpreadsheetColName(String spreadsheetColName) {
        this.spreadsheetColName = spreadsheetColName;
    }

    public String getTagName() {
        return tagName;
    }

    public void setTagName(String tagName) {
        this.tagName = tagName;
    }

    public String getParentTagName() {
        return parentTagName;
    }

    public void setParentTagName(String parentTagName) {
        this.parentTagName = parentTagName;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(String displayOrder) {
        this.displayOrder = displayOrder;
    }

    public List<String> getKeywordWordSearch() {
        return keywordWordSearch;
    }

    public void setKeywordWordSearch(List<String> keywordWordSearch) {
        this.keywordWordSearch = keywordWordSearch;
    }

    @Override
    public String toString() {
        return "TagSpecConfig{" +
                "spreadsheetColName='" + spreadsheetColName + '\'' +
                ", tagName='" + tagName + '\'' +
                ", parentTagName='" + parentTagName + '\'' +
                ", type='" + type + '\'' +
                ", displayName='" + displayName + '\'' +
                ", displayOrder='" + displayOrder + '\'' +
                ", keywordWordSearch=" + keywordWordSearch +
                '}';
    }
}

