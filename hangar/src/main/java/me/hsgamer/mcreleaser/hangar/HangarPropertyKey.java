package me.hsgamer.mcreleaser.hangar;

import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;

import java.util.function.Function;

public interface HangarPropertyKey {
    String PREFIX = "hangar";

    PropertyKey<String> KEY = new PropertyKey<>(PREFIX, "key", Function.identity());
    PropertyKey<String> PROJECT = new PropertyKey<>(PREFIX, "project", Function.identity());
    PropertyKey<String> CHANNEL = new PropertyKey<>(PREFIX, "channel", Function.identity());
    PropertyKey<String> PLATFORM = new PropertyKey<>(PREFIX, "platform", Function.identity());
    PropertyKey<String> GAME_VERSIONS = new PropertyKey<>(PREFIX, "gameVersions", CommonPropertyKey.GAME_VERSIONS);
    PropertyKey<String> DEPENDENCIES = new PropertyKey<>(PREFIX, "dependencies", Function.identity());
    PropertyKey<FileBundle> FILES = new PropertyKey<>(PREFIX, "files", CommonPropertyKey.FILES);
}
