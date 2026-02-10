package serverCode.Handlers;

import com.sun.net.httpserver.HttpExchange;
import serverCode.Responses.BASE_RESPONSE;
import java.io.IOException;
import java.io.InputStream;

import static java.net.HttpURLConnection.HTTP_INTERNAL_ERROR;
import static java.net.HttpURLConnection.HTTP_OK;

public class HanTagMapping extends BASE_HANDLER {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!checkMethodIs("GET", exchange)) return;
        try (InputStream fs = getClass().getResourceAsStream("/txtFiles/tagMapping.json")) {
            if (fs == null) throw new RuntimeException("tagMapping.json not found on classpath");
            BASE_RESPONSE response = new BASE_RESPONSE(readString(fs), true);
            sendResponse(response, exchange, HTTP_OK);
        } catch (IOException e) {
            sendResponse(new BASE_RESPONSE(e.getMessage(), false), exchange, HTTP_INTERNAL_ERROR);
        }
    }
}
