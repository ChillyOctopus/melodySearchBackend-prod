package serverCode.Handlers;

import com.sun.net.httpserver.HttpExchange;
import serverCode.Requests.ReqSearchMusic;
import serverCode.Responses.ResSearchMusic;
import serverCode.Services.SearchMusic;

import java.io.IOException;

import static java.net.HttpURLConnection.HTTP_INTERNAL_ERROR;
import static java.net.HttpURLConnection.HTTP_OK;

/**
 * This class handles the /searchMusic endpoint
 */
public class HanSearchMusic extends BASE_HANDLER {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!checkMethodIs("POST", exchange)) return;

//        System.out.println("Inside HanSearchMusic");
        ReqSearchMusic request = getRequest(exchange, ReqSearchMusic.class);
//        System.out.println("Got request: "+request.toString());
        SearchMusic service = new SearchMusic();
//        System.out.println("Created SearchMusic service");
        ResSearchMusic response = service.search(request);
//        System.out.println("Response: "+response.toString());

        if (response.isSuccess()) {
            sendResponse(response, exchange, HTTP_OK);
        } else {
            sendResponse(response, exchange, HTTP_INTERNAL_ERROR);
        }
    }
}
