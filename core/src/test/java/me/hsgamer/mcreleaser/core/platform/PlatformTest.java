package me.hsgamer.mcreleaser.core.platform;

import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlatformTest {
    private static final PropertyKey<String> REQUIRED = new PropertyKey<>("required", Function.identity());
    private static final PropertyKey<String> OPTIONAL = new PropertyKey<>("optional", Function.identity());

    @Test
    void returnsMissingRequiredKeys() {
        Platform platform = new Platform() {
            @Override
            public Map<PropertyKey<?>, Boolean> getPropertyKeys() {
                return Map.ofEntries(
                        Map.entry(REQUIRED, true),
                        Map.entry(OPTIONAL, false)
                );
            }

            @Override
            public Optional<BatchRunnable> createUploadRunnable(SystemContext context) {
                return Optional.empty();
            }
        };
        SystemContext context = new SystemContext() {
            @Override
            public String getRawValue(String key) {
                return null;
            }
        };

        assertEquals(List.of(REQUIRED), platform.getMissingPropertyKeys(context));
    }
}
