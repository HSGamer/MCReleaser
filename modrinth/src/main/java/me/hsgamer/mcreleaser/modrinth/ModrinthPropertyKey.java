package me.hsgamer.mcreleaser.modrinth;

import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;

import java.util.function.Function;

public interface ModrinthPropertyKey {
    String PREFIX = "modrinth";

    PropertyKey<String> TOKEN = new PropertyKey<>(PREFIX, "token", Function.identity());
    PropertyKey<String> PROJECT = new PropertyKey<>(PREFIX, "project", Function.identity());
    PropertyKey<String> VERSION_TYPE = new PropertyKey<>(PREFIX, "versionType", Function.identity());
    PropertyKey<String> GAME_VERSIONS = new PropertyKey<>(PREFIX, "gameVersions", CommonPropertyKey.GAME_VERSIONS);
    PropertyKey<String> GAME_VERSION_TYPE = new PropertyKey<>(PREFIX, "gameVersionType", CommonPropertyKey.GAME_VERSION_TYPE);
    PropertyKey<Boolean> FEATURED = new PropertyKey<>(PREFIX, "featured", Boolean::parseBoolean);
    PropertyKey<String> LOADERS = new PropertyKey<>(PREFIX, "loaders", Function.identity());
    PropertyKey<String> DEPENDENCIES = new PropertyKey<>(PREFIX, "dependencies", Function.identity());
    PropertyKey<String> ENDPOINT = new PropertyKey<>(PREFIX, "endpoint", Function.identity());
    PropertyKey<FileBundle> FILES = new PropertyKey<>(PREFIX, "files", CommonPropertyKey.FILES);
}
