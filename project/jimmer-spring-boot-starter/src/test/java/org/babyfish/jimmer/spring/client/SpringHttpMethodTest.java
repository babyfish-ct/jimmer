package org.babyfish.jimmer.spring.client;

import org.babyfish.jimmer.client.runtime.Operation;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMethod;

import static org.junit.jupiter.api.Assertions.*;

public class SpringHttpMethodTest {

    @Test
    public void preserveAllExplicitRequestMethods() {
        // Exercise QUERY when running with newer Spring versions without
        // referencing an enum constant that is missing in Spring 5.
        RequestMethod[] methods = RequestMethod.values();
        Operation.HttpMethod[] parsed = Metadatas.httpMethods(methods);
        assertEquals(methods.length, parsed.length);
        for (int i = 0; i < methods.length; i++) {
            assertEquals(methods[i].name(), parsed[i].name());
        }
    }

    @Test
    public void defaultToGetOnlyForAnEmptyMapping() {
        assertArrayEquals(
                new Operation.HttpMethod[] { Operation.HttpMethod.GET },
                Metadatas.httpMethods(new RequestMethod[0])
        );
    }
}
