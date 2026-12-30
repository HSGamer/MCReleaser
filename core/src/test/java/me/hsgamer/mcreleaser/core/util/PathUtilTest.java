package me.hsgamer.mcreleaser.core.util;

import me.hsgamer.mcreleaser.core.file.FileBundle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PathUtilTest {
    @TempDir
    Path tempDir;

    private void touch(String relativePath) throws IOException {
        Path file = tempDir.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "test");
    }

    private Set<String> names(FileBundle bundle) {
        return bundle.allFiles().stream()
                .map(file -> tempDir.relativize(file.toPath()).toString().replace('\\', '/'))
                .collect(Collectors.toSet());
    }

    @Test
    void globstarMatchesRootAndNestedFiles() throws IOException {
        touch("a.jar");
        touch("sub/b.jar");
        touch("sub/deep/c.jar");

        FileBundle bundle = PathUtil.getFileBundle(tempDir, "**/*.jar");

        assertEquals(Set.of("a.jar", "sub/b.jar", "sub/deep/c.jar"), names(bundle));
    }

    @Test
    void globstarMiddleMatchesZeroOrMoreDirectories() throws IOException {
        touch("build/main.jar");
        touch("build/a/b/extra.jar");

        FileBundle bundle = PathUtil.getFileBundle(tempDir, "build/**/*.jar");

        assertEquals(Set.of("build/main.jar", "build/a/b/extra.jar"), names(bundle));
    }

    @Test
    void negationExcludesMatchingFiles() throws IOException {
        touch("build/libs/main.jar");
        touch("build/libs/main-sources.jar");

        FileBundle bundle = PathUtil.getFileBundle(tempDir, "build/libs/*.jar", "!build/libs/*-sources.jar");

        assertEquals(Set.of("build/libs/main.jar"), names(bundle));
        assertEquals("build/libs/main.jar", tempDir.relativize(bundle.primaryFile().toPath()).toString().replace('\\', '/'));
    }

    @Test
    void doubleNegationFlipsBackToInclude() throws IOException {
        touch("a.jar");
        touch("b.jar");

        FileBundle bundle = PathUtil.getFileBundle(tempDir, "*.jar", "!a.jar", "!!a.jar");

        assertEquals(Set.of("a.jar", "b.jar"), names(bundle));
    }

    @Test
    void starAndQuestionDoNotCrossDirectories() throws IOException {
        touch("a.jar");
        touch("sub/a.jar");
        touch("b1.jar");

        assertEquals(Set.of("a.jar"), names(PathUtil.getFileBundle(tempDir, "?.jar")));
        assertEquals(Set.of("a.jar", "b1.jar"), names(PathUtil.getFileBundle(tempDir, "*.jar")));
    }

    @Test
    void hiddenFilesAndCharClasses() throws IOException {
        touch(".hidden.jar");
        touch("a.jar");
        touch("b.jar");
        touch("c.jar");

        assertEquals(Set.of("a.jar", "b.jar"), names(PathUtil.getFileBundle(tempDir, "[ab].jar")));
        assertEquals(Set.of(".hidden.jar"), names(PathUtil.getFileBundle(tempDir, ".*.jar")));
        assertEquals(Set.of("a.jar", "c.jar"), names(PathUtil.getFileBundle(tempDir, "[!b].jar")));
    }

    @Test
    void escapedLiteralBracketMatches() throws IOException {
        touch("[x].jar");

        assertEquals(Set.of("[x].jar"), names(PathUtil.getFileBundle(tempDir, "[[]x].jar")));
    }
}
