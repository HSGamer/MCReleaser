package me.hsgamer.mcreleaser.core.property;

import me.hsgamer.mcreleaser.core.file.FileBundle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PropertyKeyTest {
    @TempDir
    Path tempDir;

    private static SystemContext context(Path workingDirectory, Map<String, String> values) {
        return new SystemContext() {
            @Override
            public String getRawValue(String key) {
                return values.get(key);
            }

            @Override
            public Path getWorkingDirectory() {
                return workingDirectory;
            }
        };
    }

    @Test
    void parsesTypedValue() {
        PropertyKey<Boolean> flag = new PropertyKey<>("flag", Boolean::parseBoolean);
        SystemContext context = context(tempDir, Map.of("flag", "true"));

        assertEquals(true, context.get(flag));
        assertEquals(true, context.get(flag, false));

        SystemContext absent = context(tempDir, Map.of());
        assertNull(absent.get(flag));
        assertEquals(false, absent.get(flag, false));
    }

    @Test
    void childFallsBackToParent() {
        PropertyKey<String> parent = new PropertyKey<>("commonValue", value -> value);
        PropertyKey<String> child = new PropertyKey<>("platformValue", parent);

        SystemContext onlyParent = context(tempDir, Map.of("commonValue", "from-parent"));
        assertEquals("from-parent", onlyParent.get(child));

        SystemContext both = context(tempDir, Map.of("commonValue", "from-parent", "platformValue", "from-child"));
        assertEquals("from-child", both.get(child));

        SystemContext neither = context(tempDir, Map.of());
        assertNull(neither.get(child));
    }

    @Test
    void childValueWorksWhenParentIsAbsent() {
        PropertyKey<String> parent = new PropertyKey<>("commonValue", value -> value);
        PropertyKey<String> child = new PropertyKey<>("platformValue", parent);

        SystemContext onlyChild = context(tempDir, Map.of("platformValue", "own"));
        assertEquals("own", onlyChild.get(child));
    }

    @Test
    void childParserReceivesParentValue() {
        PropertyKey<String> parent = new PropertyKey<>("commonValue", value -> value);
        PropertyKey<String> child = new PropertyKey<>("platformValue", parent, (parentValue, value) -> {
            if (value != null) {
                return (parentValue == null ? "" : parentValue + ":") + value;
            }
            return parentValue == null ? null : parentValue + ":derived";
        });

        SystemContext onlyParent = context(tempDir, Map.of("commonValue", "base"));
        assertEquals("base:derived", onlyParent.get(child));

        SystemContext both = context(tempDir, Map.of("commonValue", "base", "platformValue", "own"));
        assertEquals("base:own", both.get(child));

        SystemContext onlyChild = context(tempDir, Map.of("platformValue", "own"));
        assertEquals("own", onlyChild.get(child));

        SystemContext neither = context(tempDir, Map.of());
        assertNull(neither.get(child));
    }

    @Test
    void parentCanHaveDifferentType() {
        PropertyKey<String> parent = new PropertyKey<>("timeoutSeconds", value -> value);
        PropertyKey<Integer> child = new PropertyKey<>("timeoutMs", parent, (parentValue, value) -> {
            String raw = value != null ? value : parentValue;
            return raw == null ? null : Integer.parseInt(raw) * 1000;
        });

        SystemContext inherited = context(tempDir, Map.of("timeoutSeconds", "15"));
        assertEquals(15000, inherited.get(child));

        SystemContext overridden = context(tempDir, Map.of("timeoutSeconds", "15", "timeoutMs", "20"));
        assertEquals(20000, overridden.get(child));
    }

    @Test
    void cachesResolvedValues() {
        AtomicInteger parseCount = new AtomicInteger();
        PropertyKey<String> parent = new PropertyKey<>("commonValue", value -> {
            parseCount.incrementAndGet();
            return value;
        });
        PropertyKey<String> child1 = new PropertyKey<>("platformValue1", parent);
        PropertyKey<String> child2 = new PropertyKey<>("platformValue2", parent);

        SystemContext context = context(tempDir, Map.of("commonValue", "base"));
        assertEquals("base", context.get(child1));
        assertEquals("base", context.get(child2));
        assertEquals("base", context.get(parent));
        assertEquals(1, parseCount.get());
    }

    @Test
    void getRequiredFailsWhenMissing() {
        PropertyKey<String> key = new PropertyKey<>("value", value -> value);
        SystemContext context = context(tempDir, Map.of());

        assertThrows(IllegalArgumentException.class, () -> context.getRequired(key));
    }

    @Test
    void setDefaultOnlyAppliesWhenAbsent() {
        PropertyKey<String> key = new PropertyKey<>("value", value -> value);

        SystemContext empty = context(tempDir, Map.of());
        empty.setDefault(key, "fallback");
        assertEquals("fallback", empty.get(key));

        SystemContext present = context(tempDir, Map.of("value", "configured"));
        present.setDefault(key, "fallback");
        assertEquals("configured", present.get(key));
    }

    @Test
    void filesPropertyParsesGlobsAndInherits() throws IOException {
        Files.writeString(tempDir.resolve("a.jar"), "test");
        Files.createDirectories(tempDir.resolve("sub"));
        Files.writeString(tempDir.resolve("sub/b.jar"), "test");

        PropertyKey<FileBundle> childFiles = new PropertyKey<>("platformFiles", CommonPropertyKey.FILES);

        SystemContext inherited = context(tempDir, Map.of("files", "**/*.jar"));
        assertEquals(Set.of("a.jar", "sub/b.jar"), names(inherited.getRequired(childFiles)));

        SystemContext overridden = context(tempDir, Map.of("files", "**/*.jar", "platformFiles", "*.jar"));
        assertEquals(Set.of("a.jar"), names(overridden.getRequired(childFiles)));
    }

    private Set<String> names(FileBundle bundle) {
        return bundle.allFiles().stream()
                .map(file -> tempDir.relativize(file.toPath()).toString().replace('\\', '/'))
                .collect(Collectors.toSet());
    }
}
