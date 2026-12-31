package org.babyfish.jimmer.spring.cfg;

import org.babyfish.jimmer.client.generator.openapi.OpenApiVersion;
import org.babyfish.jimmer.spring.client.OpenApiController;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

public class OpenApiVersionPropertyTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner()
                    .withUserConfiguration(
                            JimmerJacksonConfig.class,
                            ServletControllerConfiguration.class,
                            PropertiesConfig.class
                    );

    @Test
    public void defaultsToLatestOpenApiVersion() {
        runner.withPropertyValues("jimmer.client.openapi.path=/openapi.yml")
                .run(ctx -> {
                    assertNull(ctx.getStartupFailure());
                    JimmerProperties properties = ctx.getBean(JimmerProperties.class);
                    assertEquals(OpenApiVersion.V3_2_1, properties.getClient().getOpenapi().getVersion());

                    String yaml = downloadOpenApi(ctx.getBean(OpenApiController.class));
                    assertTrue(yaml.startsWith("openapi: 3.2.1\n"), yaml);
                    assertTrue(yaml.contains("'200':"), yaml);
                    assertFalse(yaml.contains("nullable: true"), yaml);
                });
    }

    @Test
    public void allowsPinningOpenApi301() {
        runner.withPropertyValues(
                        "jimmer.client.openapi.path=/openapi.yml",
                        "jimmer.client.openapi.version=3.0.1"
                )
                .run(ctx -> {
                    assertNull(ctx.getStartupFailure());
                    JimmerProperties properties = ctx.getBean(JimmerProperties.class);
                    assertEquals(OpenApiVersion.V3_0_1, properties.getClient().getOpenapi().getVersion());

                    String yaml = downloadOpenApi(ctx.getBean(OpenApiController.class));
                    assertTrue(yaml.startsWith("openapi: 3.0.1\n"), yaml);
                    assertTrue(yaml.contains("        200:\n"), yaml);
                    assertTrue(yaml.contains("nullable: true"), yaml);
                    assertFalse(yaml.contains("'200':"), yaml);
                    assertFalse(yaml.contains("anyOf:"), yaml);
                    assertFalse(yaml.contains("type: 'null'"), yaml);
                });
    }

    @Test
    public void acceptsShortAndExplicitVersionStrings() {
        runner.withPropertyValues("jimmer.client.openapi.version=3.0")
                .run(ctx -> {
                    assertNull(ctx.getStartupFailure());
                    assertEquals(
                            OpenApiVersion.V3_0_1,
                            ctx.getBean(JimmerProperties.class).getClient().getOpenapi().getVersion()
                    );
                });
        runner.withPropertyValues("jimmer.client.openapi.version=3.2.1")
                .run(ctx -> {
                    assertNull(ctx.getStartupFailure());
                    assertEquals(
                            OpenApiVersion.V3_2_1,
                            ctx.getBean(JimmerProperties.class).getClient().getOpenapi().getVersion()
                    );
                });
    }

    @Test
    public void rejectsUnsupportedOpenApiVersion() {
        runner.withPropertyValues("jimmer.client.openapi.version=2.0")
                .run(ctx -> {
                    Throwable failure = ctx.getStartupFailure();
                    assertNotNull(failure);
                    Throwable root = failure;
                    while (root.getCause() != null) {
                        root = root.getCause();
                    }
                    assertInstanceOf(IllegalArgumentException.class, root);
                    assertTrue(root.getMessage().contains("jimmer.client.openapi.version"), root.getMessage());
                });
    }

    @Test
    public void bundlesSwaggerUiVersionSupportingOpenApi32() {
        assertEquals("5.36.0", SwaggerUiVersion.DEFAULT_VALUE);
    }

    private static String downloadOpenApi(OpenApiController controller) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        controller.download(null).getBody().writeTo(out);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    @EnableConfigurationProperties(JimmerProperties.class)
    static class PropertiesConfig {}
}
