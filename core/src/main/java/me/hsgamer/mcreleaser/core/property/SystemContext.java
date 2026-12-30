package me.hsgamer.mcreleaser.core.property;

import me.hsgamer.mcreleaser.core.util.Validate;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public abstract class SystemContext {
    private static final Logger NOOP_LOGGER = new Logger() {
    };

    private final Map<PropertyKey<?>, Optional<Object>> cache = new ConcurrentHashMap<>();

    @Nullable
    public abstract String getRawValue(String key);

    public Path getWorkingDirectory() {
        return Paths.get(".");
    }

    public Logger getLogger(Class<?> clazz) {
        return getLogger(clazz.getName());
    }

    public Logger getLogger(String name) {
        return NOOP_LOGGER;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    public <T> T get(PropertyKey<T> key) {
        Optional<Object> cached = cache.get(key);
        if (cached != null) {
            return (T) cached.orElse(null);
        }
        T value = key.getValue(this);
        cache.putIfAbsent(key, Optional.ofNullable(value));
        return value;
    }

    public <T> T get(PropertyKey<T> key, T defaultValue) {
        T value = get(key);
        return value == null ? defaultValue : value;
    }

    public <T> T getRequired(PropertyKey<T> key) {
        T value = get(key);
        Validate.checkNotNull(value, "Missing required property key: " + key.getKey());
        return value;
    }

    public <T> void setDefault(PropertyKey<T> key, T value) {
        if (get(key) != null) {
            return;
        }
        cache.put(key, Optional.ofNullable((Object) value));
    }

    public interface Logger {
        default void info(String message, Object... args) {
        }

        default void warn(String message, Object... args) {
        }

        default void error(String message, Object... args) {
        }
    }
}
