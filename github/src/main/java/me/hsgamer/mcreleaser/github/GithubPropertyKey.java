package me.hsgamer.mcreleaser.github;

import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;

import java.util.function.Function;

public interface GithubPropertyKey {
    String PREFIX = "github";

    PropertyKey<String> TOKEN = new PropertyKey<>(PREFIX, "token", Function.identity());
    PropertyKey<String> REPOSITORY = new PropertyKey<>(PREFIX, "repository", Function.identity());
    PropertyKey<String> REF = new PropertyKey<>(PREFIX, "ref", Function.identity());
    PropertyKey<Boolean> DRAFT = new PropertyKey<>(PREFIX, "draft", Boolean::parseBoolean);
    PropertyKey<Boolean> PRERELEASE = new PropertyKey<>(PREFIX, "prerelease", Boolean::parseBoolean);
    PropertyKey<FileBundle> FILES = new PropertyKey<>(PREFIX, "files", CommonPropertyKey.FILES);
}
