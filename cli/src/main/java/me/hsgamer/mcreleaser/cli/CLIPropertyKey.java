package me.hsgamer.mcreleaser.cli;

import me.hsgamer.mcreleaser.core.property.PropertyKey;

import java.util.function.Function;

public interface CLIPropertyKey {
    PropertyKey<String> PLATFORMS = new PropertyKey<>("platforms", Function.identity());
    PropertyKey<Boolean> SYNC = new PropertyKey<>("sync", Boolean::parseBoolean);
    PropertyKey<Boolean> ANNOUNCE_MISSING_KEY = new PropertyKey<>("announceMissingKey", Boolean::parseBoolean);
}
