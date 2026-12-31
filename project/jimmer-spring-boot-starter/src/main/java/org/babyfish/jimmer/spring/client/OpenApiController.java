package org.babyfish.jimmer.spring.client;

import org.babyfish.jimmer.client.generator.openapi.OpenApiGenerator;
import org.babyfish.jimmer.client.runtime.Metadata;
import org.babyfish.jimmer.json.JsonCodec;
import org.babyfish.jimmer.spring.cfg.JimmerProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

@Controller
public class OpenApiController {

    private final JimmerProperties properties;

    private final JsonCodec jsonCodec;

    public OpenApiController(JimmerProperties properties) {
        this(properties, JsonCodec.jsonCodec());
    }

    @Autowired
    public OpenApiController(JimmerProperties properties, JsonCodec jsonCodec) {
        this.properties = properties;
        this.jsonCodec = jsonCodec;
    }

    @GetMapping("${jimmer.client.openapi.path}")
    public ResponseEntity<StreamingResponseBody> download(
            @RequestParam(name = "groups", required = false) String groups
    ) {
        Metadata metadata = Metadatas.create(
                false,
                groups,
                properties.getClient().getUriPrefix(),
                jsonCodec
        );
        OpenApiGenerator generator = new OpenApiGenerator(
                metadata,
                properties.getClient().getOpenapi().getProperties(),
                properties.getClient().getOpenapi().getVersion()
        ) {
            @Override
            protected int errorHttpStatus() {
                return properties.getErrorTranslator().getHttpStatus();
            }
        };
        HttpHeaders headers = new HttpHeaders();
        headers.add("Content-Type", "application/yml");
        StreamingResponseBody body = out -> {
            Writer writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
            generator.generate(writer);
            writer.flush();
        };
        return ResponseEntity.ok().headers(headers).body(body);
    }
}
