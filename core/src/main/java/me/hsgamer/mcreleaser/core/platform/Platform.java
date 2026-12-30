package me.hsgamer.mcreleaser.core.platform;

import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;

import java.util.List;
import java.util.Optional;

public interface Platform {
    default void prepare(SystemContext context) {
    }

    default List<PropertyKey<?>> getRequiredPropertyKeys() {
        return List.of();
    }

    default List<PropertyKey<?>> getMissingPropertyKeys(SystemContext context) {
        return getRequiredPropertyKeys().stream()
                .filter(key -> context.get(key) == null)
                .toList();
    }

    Optional<BatchRunnable> createUploadRunnable(SystemContext context);
}
