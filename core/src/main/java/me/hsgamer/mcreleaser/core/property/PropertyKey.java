package me.hsgamer.mcreleaser.core.property;

import me.hsgamer.mcreleaser.core.util.Validate;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;
import java.util.function.Function;

public class PropertyKey<T> {
    private final String key;
    @Nullable
    private final PropertyKey<?> parent;
    private final BiFunction<SystemContext, String, T> parser;

    public PropertyKey(String key, Function<String, T> parser) {
        this(key, (context, value) -> parser.apply(value), null);
    }

    public PropertyKey(String key, PropertyKey<T> parent) {
        this(key, (context, value) -> value != null ? parent.parser.apply(context, value) : context.get(parent), parent);
    }

    // parser receives (nullable parentValue, nullable raw value)
    public <P> PropertyKey(String key, PropertyKey<P> parent, BiFunction<P, String, T> parser) {
        this(key, (context, value) -> {
            P parentValue = context.get(parent);
            return value == null && parentValue == null ? null : parser.apply(parentValue, value);
        }, parent);
    }

    public PropertyKey(String prefix, String key, Function<String, T> parser) {
        this(prefixKey(prefix, key), parser);
    }

    public PropertyKey(String prefix, String key, PropertyKey<T> parent) {
        this(prefixKey(prefix, key), parent);
    }

    public <P> PropertyKey(String prefix, String key, PropertyKey<P> parent, BiFunction<P, String, T> parser) {
        this(prefixKey(prefix, key), parent, parser);
    }

    private PropertyKey(String key, BiFunction<SystemContext, String, T> parser, @Nullable PropertyKey<?> parent) {
        this.key = key;
        this.parent = parent;
        this.parser = parser;
    }

    public static <T> PropertyKey<T> of(String key, BiFunction<SystemContext, String, T> parser) {
        return new PropertyKey<>(key, parser, null);
    }

    private static String prefixKey(String prefix, String key) {
        Validate.check(!key.isEmpty(), "Key cannot be empty");
        return prefix + key.substring(0, 1).toUpperCase() + key.substring(1);
    }

    public String getKey() {
        return key;
    }

    @Nullable
    public PropertyKey<?> getParent() {
        return parent;
    }

    @Nullable
    public T getValue(SystemContext context) {
        String value = context.getRawValue(key);
        if (value == null && parent == null) {
            return null;
        }
        return parser.apply(context, value);
    }

    public T getValue(SystemContext context, T defaultValue) {
        T value = getValue(context);
        return value == null ? defaultValue : value;
    }
}
