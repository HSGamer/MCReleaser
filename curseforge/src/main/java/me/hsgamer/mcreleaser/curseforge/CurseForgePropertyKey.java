package me.hsgamer.mcreleaser.curseforge;

import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;

import java.util.function.Function;

public interface CurseForgePropertyKey {
    String PREFIX = "curseforge";

    PropertyKey<String> TOKEN = new PropertyKey<>(PREFIX, "token", Function.identity());
    PropertyKey<String> PROJECT = new PropertyKey<>(PREFIX, "project", Function.identity());
    PropertyKey<String> TYPE = new PropertyKey<>(PREFIX, "type", Function.identity());
    PropertyKey<String> RELEASE_TYPE = new PropertyKey<>(PREFIX, "releaseType", Function.identity());
    PropertyKey<String> GAME_VERSIONS = new PropertyKey<>(PREFIX, "gameVersions", CommonPropertyKey.GAME_VERSIONS);
    PropertyKey<String> RELATIONS = new PropertyKey<>(PREFIX, "relations", Function.identity());
    PropertyKey<String> MOD_LOADERS = new PropertyKey<>(PREFIX, "modLoaders", Function.identity());
    PropertyKey<String> JAVA_VERSION = new PropertyKey<>(PREFIX, "javaVersion", Function.identity());
    PropertyKey<String> ENVIRONMENT = new PropertyKey<>(PREFIX, "environment", Function.identity());
    PropertyKey<Boolean> MANUAL = new PropertyKey<>(PREFIX, "manual", Boolean::parseBoolean);
    PropertyKey<FileBundle> FILES = new PropertyKey<>(PREFIX, "files", CommonPropertyKey.FILES);
}
