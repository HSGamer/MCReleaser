package me.hsgamer.mcreleaser.github;

import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GithubPlatformTest {
    private static SystemContext context(Map<String, String> values) {
        return new SystemContext() {
            @Override
            @Nullable
            public String getRawValue(String key) {
                return values.get(key);
            }
        };
    }

    @Test
    void prepareSetsVersionAndNameFromRef() {
        GithubPlatform platform = new GithubPlatform();
        SystemContext context = context(Map.of("githubRef", "refs/tags/1.2.3"));

        platform.prepare(context);

        assertEquals("1.2.3", context.get(CommonPropertyKey.VERSION));
        assertEquals("1.2.3", context.get(CommonPropertyKey.NAME));
    }

    @Test
    void prepareKeepsExistingVersionAndName() {
        GithubPlatform platform = new GithubPlatform();
        SystemContext context = context(Map.of(
                "githubRef", "refs/tags/1.2.3",
                "version", "2.0.0",
                "name", "Custom"
        ));

        platform.prepare(context);

        assertEquals("2.0.0", context.get(CommonPropertyKey.VERSION));
        assertEquals("Custom", context.get(CommonPropertyKey.NAME));
    }
}
