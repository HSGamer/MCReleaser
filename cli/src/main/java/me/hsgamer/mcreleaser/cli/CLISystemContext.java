package me.hsgamer.mcreleaser.cli;

import me.hsgamer.mcreleaser.core.property.SystemContext;
import org.jetbrains.annotations.Nullable;

public class CLISystemContext extends SystemContext {
    @Override
    public Logger getLogger(String name) {
        return new CLILogger(name);
    }

    @Override
    @Nullable
    public String getRawValue(String key) {
        String value = System.getenv(camelToConstant(key));
        if (value == null) {
            value = System.getProperty(key);
        }
        return value;
    }

    private static String camelToConstant(String camel) {
        StringBuilder constant = new StringBuilder();
        for (char c : camel.toCharArray()) {
            if (Character.isUpperCase(c)) {
                constant.append('_');
            }
            constant.append(Character.toUpperCase(c));
        }
        return constant.toString();
    }
}
