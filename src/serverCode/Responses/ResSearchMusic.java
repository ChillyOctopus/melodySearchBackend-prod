package serverCode.Responses;
import java.util.HashMap;
import java.util.List;


/**
 * This class is the response object for the /searchMusic endpoint
 */
public class ResSearchMusic extends BASE_RESPONSE {

    public ResSearchMusic(String message, boolean success, List<ResSearchMusic.SearchResponse> responses, long total) {
        super(message, success);
        this.responses = responses;
        this.total = total;
    }

    public List<SearchResponse> responses;
    public long total;

    public List<SearchResponse> getResponses() {
        return responses;
    }

    public void setResponses(List<SearchResponse> responses) {
        this.responses = responses;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    @Override
    public String toString() {
        return "ResSearchMusic{" +
                "responses=" + responses +
                ", total=" + total +
                ", message='" + message + '\'' +
                ", success=" + success +
                '}';
    }

    public static class SearchResponse {
        private List<String> partialMusic;
        private String meiSkeleton;
        private String source_name;
        private HashMap<String, String> mei_metadata;

        public SearchResponse(List<String> partialMusic, String meiSkeleton, String source_name, HashMap<String, String> mei_metadata) {
            this.partialMusic = partialMusic;
            this.meiSkeleton = meiSkeleton;
            this.source_name = source_name;
            this.mei_metadata = mei_metadata;
        }

        public List<String> getPartialMusic() {
            return partialMusic;
        }

        public void setPartialMusic(List<String> partialMusic) {
            this.partialMusic = partialMusic;
        }

        public String getMeiSkeleton() {
            return meiSkeleton;
        }

        public void setMeiSkeleton(String meiSkeleton) {
            this.meiSkeleton = meiSkeleton;
        }

        public HashMap<String, String> getMei_metadata() {
            return mei_metadata;
        }

        public void setMei_metadata(HashMap<String, String> mei_metadata) {
            this.mei_metadata = mei_metadata;
        }

        public String getSource_name() {
            return source_name;
        }

        public void setSource_name(String source_name) {
            this.source_name = source_name;
        }

        @Override
        public String toString() {
            return "SearchResponse{" +
                    "partialMusic=" + partialMusic +
                    ", meiSkeleton='" + meiSkeleton + '\'' +
                    ", mei_metadata=" + mei_metadata +
                    ", source_name=" + source_name +
                    '}';
        }
    }
}