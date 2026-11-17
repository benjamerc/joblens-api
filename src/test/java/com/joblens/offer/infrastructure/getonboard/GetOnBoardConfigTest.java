package com.joblens.offer.infrastructure.getonboard;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GetOnBoardConfigTest {

    private static final String PAGE_BODY = """
            {
              "data": [{
                "id": "desarrollador-java-sonda-santiago",
                "type": "job",
                "attributes": {"title": "Desarrollador Java", "remote_modality": "hybrid", "countries": ["Chile"]},
                "links": {"public_url": "https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago"}
              }],
              "meta": {"page": 1, "per_page": 20, "total_pages": 1}
            }
            """;

    private final AtomicReference<String> receivedPath = new AtomicReference<>();
    private final AtomicReference<String> receivedAccept = new AtomicReference<>();
    // Handlers run here, not on the dispatcher thread, so stop() is not blocked by a slow handler.
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private HttpServer server;
    private volatile Duration responseDelay = Duration.ZERO;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::respond);
        server.setExecutor(executor);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        executor.shutdownNow();
    }

    @Test
    void getOnBoardRestClient_clientRequest_joinsBasePathAndSendsAcceptJson() {
        GetOnBoardProperties properties = properties(Duration.ofSeconds(5));
        RestClient restClient = new GetOnBoardConfig().getOnBoardRestClient(RestClient.builder(), properties);

        new GetOnBoardClient(restClient, properties).fetchPage("java", null, "ar", 1, 20);

        assertThat(receivedPath.get()).isEqualTo("/api/v0/search/jobs");
        assertThat(receivedAccept.get()).isEqualTo("application/json");
    }

    @Test
    void getOnBoardRestClient_serverSlowerThanReadTimeout_throwsRestClientException() {
        responseDelay = Duration.ofSeconds(3);
        RestClient restClient = new GetOnBoardConfig()
                .getOnBoardRestClient(RestClient.builder(), properties(Duration.ofMillis(200)));

        assertThatThrownBy(() -> restClient.get().uri("/search/jobs").retrieve().toBodilessEntity())
                .isInstanceOf(RestClientException.class);
    }

    private void respond(HttpExchange exchange) throws IOException {
        receivedPath.set(exchange.getRequestURI().getPath());
        receivedAccept.set(exchange.getRequestHeaders().getFirst("Accept"));
        try {
            Thread.sleep(responseDelay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            exchange.close();
            return;
        }
        byte[] body = PAGE_BODY.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private GetOnBoardProperties properties(Duration readTimeout) {
        URI baseUrl = URI.create("http://localhost:" + server.getAddress().getPort() + "/api/v0/");
        return new GetOnBoardProperties(baseUrl, Duration.ofSeconds(2), readTimeout, 5, 20, Duration.ofMillis(5));
    }
}
