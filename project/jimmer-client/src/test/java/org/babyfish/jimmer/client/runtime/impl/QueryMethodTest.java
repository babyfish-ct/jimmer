package org.babyfish.jimmer.client.runtime.impl;

import org.babyfish.jimmer.client.generator.openapi.OpenApiGenerator;
import org.babyfish.jimmer.client.generator.openapi.OpenApiVersion;
import org.babyfish.jimmer.client.generator.ts.TypeScriptContext;
import org.babyfish.jimmer.client.meta.TypeName;
import org.babyfish.jimmer.client.runtime.Metadata;
import org.babyfish.jimmer.client.runtime.Operation;
import org.babyfish.jimmer.client.runtime.Type;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

public class QueryMethodTest {

    interface SearchService {
        String search(String filter);
        String list();
    }

    @Test
    public void queryAndGetAtSamePath() throws NoSuchMethodException {
        String yaml = generate(Operation.HttpMethod.QUERY);
        assertTrue(yaml.startsWith("openapi: 3.2.1\n"), yaml);
        assertTrue(yaml.contains("    get:\n"), yaml);
        assertTrue(yaml.contains("    query:\n"), yaml);
        String query = yaml.substring(yaml.indexOf("    query:\n"));
        assertTrue(query.contains("operationId: search"), yaml);
        assertTrue(query.contains("requestBody:\n"), yaml);
        assertTrue(query.contains("application/json:"), yaml);
        assertTrue(query.contains("required: true"), yaml);
        assertTrue(query.contains("'200':"), yaml);
        assertTrue(query.contains("anyOf:"), yaml);
        assertTrue(query.contains("type: 'null'"), yaml);
        assertFalse(yaml.contains("nullable:"), yaml);
    }

    @Test
    public void openApi32WithoutQuery() throws NoSuchMethodException {
        String yaml = generate();
        assertTrue(yaml.startsWith("openapi: 3.2.1\n"));
        assertTrue(yaml.contains("    get:\n"));
        assertFalse(yaml.contains("    query:\n"));
        assertTrue(yaml.contains("anyOf:"), yaml);
        assertTrue(yaml.contains("type: 'null'"), yaml);
        assertFalse(yaml.contains("nullable:"), yaml);
    }

    @Test
    public void oneHandlerForPostAndQuery() throws NoSuchMethodException {
        String yaml = generate(Operation.HttpMethod.POST, Operation.HttpMethod.QUERY);
        assertEquals(1, yaml.split("    query:\n", -1).length - 1);
        assertEquals(1, yaml.split("    post:\n", -1).length - 1);
        assertTrue(yaml.contains("operationId: search\n"), yaml);
        assertTrue(yaml.contains("operationId: search_2\n"), yaml);
    }

    @Test
    public void parseOpenApiVersion() {
        assertEquals(OpenApiVersion.V3_2_1, OpenApiVersion.parse(null));
        assertEquals(OpenApiVersion.V3_2_1, OpenApiVersion.parse(""));
        assertEquals(OpenApiVersion.V3_2_1, OpenApiVersion.parse("   "));
        assertEquals(OpenApiVersion.V3_2_1, OpenApiVersion.parse("3.2.1"));
        assertEquals(OpenApiVersion.V3_2_1, OpenApiVersion.parse(" 3.2 "));
        assertEquals(OpenApiVersion.V3_2_1, OpenApiVersion.parse("v3_2_1"));
        assertEquals(OpenApiVersion.V3_0_1, OpenApiVersion.parse("3.0.1"));
        assertEquals(OpenApiVersion.V3_0_1, OpenApiVersion.parse("3.0"));
        assertEquals(OpenApiVersion.V3_0_1, OpenApiVersion.parse("V3_0_1"));

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> OpenApiVersion.parse("3.1.0")
        );
        assertTrue(ex.getMessage().contains("3.0.1"), ex.getMessage());
        assertTrue(ex.getMessage().contains("3.2.1"), ex.getMessage());
    }

    @Test
    public void openApi301WithoutQuery() throws NoSuchMethodException {
        String yaml = generate(OpenApiVersion.V3_0_1);
        assertTrue(yaml.startsWith("openapi: 3.0.1\n"), yaml);
        assertTrue(yaml.contains("    get:\n"), yaml);
        assertTrue(yaml.contains("        200:\n"), yaml);
        assertFalse(yaml.contains("'200':"), yaml);
        assertFalse(yaml.contains("anyOf:"), yaml);
        assertFalse(yaml.contains("type: 'null'"), yaml);
    }

    @Test
    public void openApi301KeepsMultiMethodDistinct() throws NoSuchMethodException {
        String yaml = generate(OpenApiVersion.V3_0_1, Operation.HttpMethod.POST, Operation.HttpMethod.PUT);
        assertTrue(yaml.startsWith("openapi: 3.0.1\n"), yaml);
        assertEquals(1, yaml.split("    post:\n", -1).length - 1);
        assertEquals(1, yaml.split("    put:\n", -1).length - 1);
        assertTrue(yaml.contains("operationId: search\n"), yaml);
        assertTrue(yaml.contains("operationId: search_2\n"), yaml);
    }

    @Test
    public void openApi301RejectsQueryMethod() throws NoSuchMethodException {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> generate(OpenApiVersion.V3_0_1, Operation.HttpMethod.QUERY)
        );
        assertTrue(ex.getMessage().contains("3.0.1"), ex.getMessage());
        assertTrue(ex.getMessage().contains("QUERY"), ex.getMessage());
        assertTrue(ex.getMessage().contains("/items"), ex.getMessage());
        assertTrue(ex.getMessage().contains("search"), ex.getMessage());
        assertTrue(ex.getMessage().contains("3.2.1"), ex.getMessage());
    }

    private static String generate(Operation.HttpMethod... methods) throws NoSuchMethodException {
        return generate(null, methods);
    }

    private static String generate(
            OpenApiVersion version,
            Operation.HttpMethod... methods
    ) throws NoSuchMethodException {
        StringBuilder yaml = new StringBuilder();
        new OpenApiGenerator(metadata(false, methods), null, version).generate(yaml);
        return yaml.toString();
    }

    @Test
    public void typeScriptExecutorSupportsQueryWithBody() throws NoSuchMethodException {
        TypeScriptContext context = new TypeScriptContext(metadata(true, Operation.HttpMethod.QUERY));
        StringBuilder executor = new StringBuilder();
        context.render(context.getRootSource("Executor"), executor);
        assertTrue(executor.toString().contains("'QUERY'"), executor.toString());
        StringBuilder service = new StringBuilder();
        context.render(context.getRootSource("services/SearchService"), service);
        assertTrue(service.toString().contains("method: 'QUERY', body: options.body"), service.toString());
    }

    private static Metadata metadata(
            boolean genericSupported,
            Operation.HttpMethod... methods
    ) throws NoSuchMethodException {
        ServiceImpl service = new ServiceImpl(SearchService.class);
        Type text = SimpleTypeImpl.of(TypeName.STRING);
        OperationImpl list = new OperationImpl(service, SearchService.class.getMethod("list"));
        list.setHttpMethods(new Operation.HttpMethod[] {Operation.HttpMethod.GET});
        list.setUri("/items");
        list.setParameters(Collections.emptyList());
        list.setExceptionTypes(Collections.emptyList());
        list.setReturnType(NullableTypeImpl.of(text));
        OperationImpl search = new OperationImpl(service, SearchService.class.getMethod("search", String.class));
        search.setHttpMethods(methods);
        search.setUri("/items");
        ParameterImpl body = new ParameterImpl("filter");
        body.setType(text);
        body.setRequestBody(true);
        search.setParameters(Collections.singletonList(body));
        search.setReturnType(NullableTypeImpl.of(text));
        search.setExceptionTypes(Collections.emptyList());
        service.setOperations(methods.length != 0 ? Arrays.asList(list, search) : Collections.singletonList(list));
        return new MetadataImpl(
                genericSupported, Collections.singletonList(service), Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
        );
    }
}
