package org.babyfish.jimmer.apt;

import org.babyfish.jimmer.meta.ImmutableType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.StringWriter;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class InheritanceVersionTest {

    @TempDir
    Path directory;

    @Test
    public void testDerivedVersion() throws Exception {
        checkHierarchy("child");
    }

    @Test
    public void testDerivedMappedVersion() throws Exception {
        checkHierarchy("childMapped");
    }

    @Test
    public void testExtraMappedVersion() throws Exception {
        checkHierarchy("extraMapped");
    }

    @Test
    public void testRootVersion() throws Exception {
        checkHierarchy("root");
    }

    @Test
    public void testRootMappedVersion() throws Exception {
        checkHierarchy("rootMapped");
    }

    private void checkHierarchy(String placement) throws Exception {
        for (String strategy : Arrays.asList("JOINED", "SINGLE_TABLE")) {
            Path output = Files.createDirectory(directory.resolve(strategy));
            boolean valid = placement.equals("root") || placement.equals("rootMapped");
            List<File> sources = Arrays.asList(
                    source(output, "Versioned", "@MappedSuperclass public interface Versioned { @Version int version(); }"),
                    source(output, "VersionedBase", "@MappedSuperclass public interface VersionedBase extends Versioned {}"),
                    source(output, "ExtraVersioned", "@MappedSuperclass public interface ExtraVersioned { @Version int revision(); }"),
                    source(output, "Animal", "@Entity @Inheritance(strategy = InheritanceType." + strategy + ") " +
                            "public interface Animal" + (placement.equals("rootMapped") ? " extends VersionedBase" : "") + " { " +
                            "@Id long id(); @Discriminator String kind(); " +
                            (placement.equals("root") || placement.equals("extraMapped") ? "@Version int version();" : "") + " }"),
                    source(output, "Dog", "@Entity @DiscriminatorValue(\"DOG\") public interface Dog extends Animal" +
                            (placement.equals("childMapped") ? ", VersionedBase" : placement.equals("extraMapped") ? ", ExtraVersioned" : "") +
                            " { " + (placement.equals("child") ? "@Version int version();" : "") + " }"),
                    source(output, "Puppy", "@Entity @DiscriminatorValue(\"PUPPY\") public interface Puppy extends Dog {}")
            );
            StringWriter messages = new StringWriter();
            assertEquals(valid, compile(output, sources, messages), messages.toString());
            if (valid) {
                try (URLClassLoader loader = new URLClassLoader(new URL[] { output.toUri().toURL() }, getClass().getClassLoader())) {
                    ImmutableType root = ImmutableType.get(loader.loadClass("repro.Animal"));
                    ImmutableType child = ImmutableType.get(loader.loadClass("repro.Puppy"));
                    assertNotNull(root.getVersionProp());
                    assertSame(root.getVersionProp().toOriginal(), child.getVersionProp().toOriginal());
                }
            } else {
                assertTrue(messages.toString().contains("@Version must be declared or inherited by inheritance root type \"repro.Animal\""), messages.toString());
                assertTrue(messages.toString().contains("repro.Dog"), messages.toString());
            }
        }
    }

    @Test
    public void testVersionBelowUnversionedMappedSuperclass() throws Exception {
        List<File> sources = Arrays.asList(
                source(directory, "Named", "@MappedSuperclass public interface Named { String name(); }"),
                source(directory, "Animal", "@Entity public interface Animal extends Named { @Id long id(); @Version int version(); }")
        );
        StringWriter messages = new StringWriter();
        assertTrue(compile(directory, sources, messages), messages.toString());
        try (URLClassLoader loader = new URLClassLoader(new URL[] { directory.toUri().toURL() }, getClass().getClassLoader())) {
            assertNotNull(ImmutableType.get(loader.loadClass("repro.Animal")).getVersionProp());
        }
    }

    private boolean compile(Path output, List<File> sources, StringWriter messages) throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "Tests require a JDK");
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            JavaCompiler.CompilationTask task = compiler.getTask(
                    messages, manager, null,
                    Arrays.asList("-classpath", System.getProperty("jimmer.test.classpath"), "-d", output.toString(), "-s", output.toString()),
                    null, manager.getJavaFileObjectsFromFiles(sources)
            );
            task.setProcessors(Collections.singletonList(new JimmerProcessor()));
            return task.call();
        }
    }

    private static File source(Path directory, String name, String declaration) throws Exception {
        Path path = directory.resolve(name + ".java");
        Files.write(path, ("package repro;\nimport org.babyfish.jimmer.sql.*;\n" + declaration).getBytes(StandardCharsets.UTF_8));
        return path.toFile();
    }
}
