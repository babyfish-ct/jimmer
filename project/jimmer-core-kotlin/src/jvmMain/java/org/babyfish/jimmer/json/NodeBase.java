package org.babyfish.jimmer.json;

/**
 * JVM-facing base of {@link Node}; declared in Java so Kotlin callers keep
 * Java platform-type nullability for chained indexing (e.g. {@code node["a"]["b"]}).
 */
public interface NodeBase {
    Node get(int index);
    Node get(String fieldName);
}
