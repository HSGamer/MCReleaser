package me.hsgamer.mcreleaser.core.platform;

import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface Platform {
    default void prepare(SystemContext context) {
    }

    default Map<PropertyKey<?>, Boolean> getPropertyKeys() {
        return Map.of();
    }

    default List<PropertyKey<?>> getMissingPropertyKeys(SystemContext context) {
        List<PropertyKey<?>> missingKeys = new ArrayList<>();
        for (Map.Entry<PropertyKey<?>, Boolean> entry : getPropertyKeys().entrySet()) {
            if (entry.getValue() && context.get(entry.getKey()) == null) {
                missingKeys.add(entry.getKey());
            }
        }
        return missingKeys;
    }

    Optional<BatchRunnable> createUploadRunnable(SystemContext context);
}
