package com.joblens.offer.infrastructure.groq;

import com.joblens.offer.infrastructure.getonboard.GetOnBoardConfig;
import com.joblens.offer.infrastructure.getonboard.GetOnBoardProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GroqConfigTest {

    private static final String COMPLETION_BODY = """
            {"choices": [{"index": 0, "message": {"role": "assistant", "content": "{\\"ok\\": true}"},
              "finish_reason": "stop"}]}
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
    void groqRestClient_clientRequest_joinsBasePathAndSendsAcceptJson() {
        GroqProperties properties = properties(Duration.ofSeconds(5));
        RestClient restClient = new GroqConfig().groqRestClient(RestClient.builder(), properties);

        new GroqClient(restClient, properties).complete("openai/gpt-oss-120b", "system", "user",
                Map.of("type", "object"));

        assertThat(receivedPath.get()).isEqualTo("/openai/v1/chat/completions");
        assertThat(receivedAccept.get()).isEqualTo("application/json");
    }

    @Test
    void groqRestClient_serverSlowerThanRequestTimeout_throwsRestClientException() {
        responseDelay = Duration.ofSeconds(3);
        RestClient restClient = new GroqConfig().groqRestClient(RestClient.builder(), properties(Duration.ofMillis(200)));

        assertThatThrownBy(() -> restClient.post().uri("/chat/completions").retrieve().toBodilessEntity())
                .isInstanceOf(RestClientException.class);
    }

    @Test
    void groqRestClient_besideGetOnBoardRestClient_isNotInjectedByType() {
        new ApplicationContextRunner()
                .withBean(RestClient.Builder.class, RestClient::builder)
                .withBean(GetOnBoardProperties.class, () -> new GetOnBoardProperties(
                        URI.create("https://www.getonbrd.com/api/v0/"), Duration.ofSeconds(5), Duration.ofSeconds(15),
                        5, 20, Duration.ofSeconds(1)))
                .withBean(GroqProperties.class, () -> properties(Duration.ofSeconds(30)))
                .withUserConfiguration(GetOnBoardConfig.class, GroqConfig.class)
                .run(context -> assertThat(context.getBean(RestClient.class))
                        .isSameAs(context.getBean("getOnBoardRestClient")));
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
        byte[] body = COMPLETION_BODY.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private GroqProperties properties(Duration requestTimeout) {
        URI baseUrl = URI.create("http://localhost:" + server.getAddress().getPort() + "/openai/v1");
        return new GroqProperties(baseUrl, "openai/gpt-oss-120b", "openai/gpt-oss-20b", "test-api-key", "low",
                requestTimeout, 3, List.of(Duration.ZERO, Duration.ZERO), Duration.ofSeconds(30));
    }
}
