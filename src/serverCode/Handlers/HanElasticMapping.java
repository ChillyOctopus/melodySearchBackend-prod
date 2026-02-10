package serverCode.Handlers;

import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.sun.net.httpserver.HttpExchange;
import serverCode.Responses.BASE_RESPONSE;
import workers.ElasticProcessor;

import java.io.IOException;
import java.io.InputStream;

import static java.net.HttpURLConnection.HTTP_INTERNAL_ERROR;
import static java.net.HttpURLConnection.HTTP_OK;

public class HanElasticMapping extends BASE_HANDLER {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!checkMethodIs("GET", exchange)) return;
        try {
            ElasticProcessor ep = new ElasticProcessor();
            String mapping = ep.getElasticMapping();
            sendResponse(new BASE_RESPONSE(mapping, true), exchange, HTTP_OK);
        } catch (ElasticsearchException e) {
            sendResponse(new BASE_RESPONSE("'Elastic' exception: "+e.getMessage(), false), exchange, HTTP_INTERNAL_ERROR);
        } catch (IOException e) {
            sendResponse(new BASE_RESPONSE("IOException: "+e.getMessage(), false), exchange, HTTP_INTERNAL_ERROR);
        }
    }
}
