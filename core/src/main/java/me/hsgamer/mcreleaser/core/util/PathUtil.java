package me.hsgamer.mcreleaser.core.util;

import com.github.jshaptic.minimatch.Minimatch;
import me.hsgamer.mcreleaser.core.file.FileBundle;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

public class PathUtil {
    public static FileBundle getFileBundle(Path currentPath, String fileGlobs) {
        List<String> globs = new ArrayList<>();
        for (String line : fileGlobs.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            globs.addAll(List.of(StringUtil.splitSpace(trimmed)));
        }
        return getFileBundle(currentPath, globs);
    }

    public static FileBundle getFileBundle(Path currentPath, List<String> fileGlobs) {
        List<GlobPattern> patterns = new ArrayList<>();
        GlobPattern primaryPattern = null;
        List<GlobPattern> secondaryPatterns = new ArrayList<>();
        for (String glob : fileGlobs) {
            GlobPattern pattern = GlobPattern.parse(glob);
            if (pattern == null) {
                continue;
            }
            patterns.add(pattern);
            if (!pattern.negated()) {
                if (primaryPattern == null) {
                    primaryPattern = pattern;
                } else {
                    secondaryPatterns.add(pattern);
                }
            }
        }

        Validate.check(primaryPattern != null, "Primary glob is empty");

        GlobPattern primary = primaryPattern;
        AtomicReference<File> primaryFileRef = new AtomicReference<>();
        List<File> secondaryFiles = new ArrayList<>();
        try (Stream<Path> pathStream = Files.walk(currentPath)) {
            pathStream
                    .filter(Files::isRegularFile)
                    .sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        Path relativePath = currentPath.relativize(path);

                        // Same as @actions/glob: the last matching pattern decides whether the file is included
                        boolean selected = false;
                        for (GlobPattern pattern : patterns) {
                            if (pattern.matches(relativePath)) {
                                selected = !pattern.negated();
                            }
                        }
                        if (!selected) {
                            return;
                        }

                        File file = path.toFile();
                        if (primary.matches(relativePath)) {
                            if (primaryFileRef.get() == null) {
                                primaryFileRef.set(file);
                                return;
                            }
                            if (secondaryPatterns.isEmpty()) {
                                secondaryFiles.add(file);
                                return;
                            }
                        }

                        if (!file.equals(primaryFileRef.get()) && secondaryPatterns.stream().anyMatch(pattern -> pattern.matches(relativePath))) {
                            secondaryFiles.add(file);
                        }
                    });
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        File primaryFile = primaryFileRef.get();
        Validate.check(primaryFile != null, "Primary file not found");

        return new FileBundle(primaryFile, secondaryFiles);
    }

    public static FileBundle getFileBundle(Path currentPath, String... fileGlobs) {
        return getFileBundle(currentPath, List.of(fileGlobs));
    }

    private record GlobPattern(boolean negated, Minimatch minimatch, boolean trailingGlobstar) {
        // The same minimatch options @actions/glob uses
        private static final int OPTIONS = Minimatch.DOT
                | Minimatch.NO_BRACE
                | Minimatch.NO_EXT
                | Minimatch.NO_COMMENT
                | Minimatch.NO_NEGATE
                | (File.separatorChar == '\\' ? Minimatch.NO_CASE : 0);

        static GlobPattern parse(String glob) {
            String value = glob.trim();
            if (value.isEmpty() || value.startsWith("#")) {
                return null;
            }

            boolean negated = false;
            while (value.startsWith("!")) {
                negated = !negated;
                value = value.substring(1).trim();
            }
            if (value.isEmpty()) {
                return null;
            }
            if (value.startsWith("./")) {
                value = value.substring(2);
            }
            if (File.separatorChar == '\\') {
                value = value.replace('\\', '/');
            }

            // @actions/glob appends a trailing slash when the pattern ends with globstar
            boolean trailingGlobstar = value.equals("**") || value.endsWith("/**");
            return new GlobPattern(negated, new Minimatch(value, OPTIONS), trailingGlobstar);
        }

        boolean matches(Path relativePath) {
            String path = relativePath.toString().replace('\\', '/');
            if (trailingGlobstar) {
                path += "/";
            }
            return minimatch.match(path);
        }
    }
}
