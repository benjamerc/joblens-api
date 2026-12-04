package com.joblens.infrastructure.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

// @Controller, not @RestController, so ApiPathConfig does not add the API base path.
@Controller
@ConditionalOnProperty(prefix = "app.openapi", name = "enabled", havingValue = "true")
public class OpenApiController {

    public static final String SPEC_PATH = "/openapi.yaml";
    public static final String UI_PATH = "/swagger-ui";

    private static final MediaType APPLICATION_YAML = new MediaType("application", "yaml", StandardCharsets.UTF_8);
    private static final MediaType TEXT_HTML = new MediaType("text", "html", StandardCharsets.UTF_8);

    private static final String UI_PAGE = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8">
              <title>JobLens API</title>
              <link rel="stylesheet" href="/webjars/swagger-ui/%1$s/swagger-ui.css">
            </head>
            <body>
              <div id="swagger-ui"></div>
              <script src="/webjars/swagger-ui/%1$s/swagger-ui-bundle.js"></script>
              <script>SwaggerUIBundle({url: "%2$s", dom_id: "#swagger-ui"});</script>
            </body>
            </html>
            """;

    private final byte[] spec;
    private final String uiPage;

    public OpenApiController() throws IOException {
        this.spec = new ClassPathResource("openapi/openapi.yaml").getContentAsByteArray();
        this.uiPage = UI_PAGE.formatted(swaggerUiVersion(), SPEC_PATH);
    }

    @GetMapping(SPEC_PATH)
    public ResponseEntity<byte[]> spec() {
        return ResponseEntity.ok().contentType(APPLICATION_YAML).body(spec);
    }

    @GetMapping(UI_PATH)
    public ResponseEntity<String> ui() {
        return ResponseEntity.ok().contentType(TEXT_HTML).body(uiPage);
    }

    // The webjar's own Maven metadata, so the asset paths follow the version declared in pom.xml.
    static String swaggerUiVersion() throws IOException {
        Properties properties = new Properties();
        try (InputStream in = new ClassPathResource("META-INF/maven/org.webjars/swagger-ui/pom.properties")
                .getInputStream()) {
            properties.load(in);
        }
        return properties.getProperty("version");
    }
}
