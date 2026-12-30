package me.hsgamer.mcreleaser.core.property;

import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.util.PathUtil;

import java.util.function.Function;

public interface CommonPropertyKey {
    PropertyKey<String> PROJECT = new PropertyKey<>("project", Function.identity());
    PropertyKey<String> NAME = new PropertyKey<>("name", Function.identity());
    PropertyKey<String> VERSION = new PropertyKey<>("version", Function.identity());
    PropertyKey<String> DESCRIPTION = new PropertyKey<>("description", Function.identity());
    PropertyKey<String> GAME_VERSIONS = new PropertyKey<>("gameVersions", Function.identity());
    PropertyKey<String> GAME_VERSION_TYPE = new PropertyKey<>("gameVersionType", Function.identity());
    PropertyKey<FileBundle> FILES = PropertyKey.of("files", (context, value) -> PathUtil.getFileBundle(context.getWorkingDirectory(), value));
}
