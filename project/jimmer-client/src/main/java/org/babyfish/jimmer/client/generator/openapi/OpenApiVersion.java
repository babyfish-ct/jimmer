package org.babyfish.jimmer.client.generator.openapi;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public enum OpenApiVersion {

    V3_0_1("3.0.1"),
    V3_2_1("3.2.1");

    public static final OpenApiVersion DEFAULT = V3_2_1;

    private final String value;

    OpenApiVersion(String value) {
        this.value = value;
    }

    @NotNull
    public String getValue() {
        return value;
    }

    public boolean supportsQueryMethod() {
        return this == V3_2_1;
    }

    @NotNull
    public static OpenApiVersion parse(@Nullable String value) {
        if (value == null) {
            return DEFAULT;
        }
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            return DEFAULT;
        }
        switch (normalized.toUpperCase(Locale.ROOT)) {
            case "3.0":
            case "3.0.1":
            case "V3_0":
            case "V3_0_1":
                return V3_0_1;
            case "3.2":
            case "3.2.1":
            case "V3_2":
            case "V3_2_1":
                return V3_2_1;
            default:
                throw new IllegalArgumentException(
                        "Unsupported OpenAPI version \"" +
                                value +
                                "\", supported values are \"3.0.1\" and \"3.2.1\""
                );
        }
    }
}
