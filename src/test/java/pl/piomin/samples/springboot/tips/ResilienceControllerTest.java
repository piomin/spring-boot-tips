package pl.piomin.samples.springboot.tips;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ResilienceControllerTest {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void retryEndpointRecovers() throws Exception {
        HttpResponse<String> response = get("/resilience/retry?failures=2").get();
        assertEquals(200, response.statusCode());
        assertEquals("OK after 3 attempt(s)", response.body());
    }

    @Test
    void retryEndpointGivesUp() throws Exception {
        assertEquals(500, get("/resilience/retry?failures=10").get().statusCode());
    }

    @Test
    void limitEndpointReturns429() throws Exception {
        CompletableFuture<HttpResponse<String>>[] calls = new CompletableFuture[4];
        for (int i = 0; i < calls.length; i++) {
            calls[i] = get("/resilience/limit?millis=500");
        }
        int ok = 0, tooMany = 0;
        for (CompletableFuture<HttpResponse<String>> call : calls) {
            int code = call.get().statusCode();
            if (code == 200) ok++;
            if (code == 429) tooMany++;
        }
        assertEquals(2, ok);
        assertEquals(2, tooMany);
    }

    private CompletableFuture<HttpResponse<String>> get(String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
    }
}
