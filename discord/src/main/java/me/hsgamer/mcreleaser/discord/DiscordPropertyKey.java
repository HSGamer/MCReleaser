package me.hsgamer.mcreleaser.discord;

import me.hsgamer.mcreleaser.core.property.PropertyKey;

import java.util.function.Function;

public interface DiscordPropertyKey {
    String PREFIX = "discord";

    PropertyKey<String> URL = new PropertyKey<>(PREFIX, "url", Function.identity());
    PropertyKey<String> FILE = new PropertyKey<>(PREFIX, "file", Function.identity());
    PropertyKey<String> PROFILE_NAME = new PropertyKey<>(PREFIX, "profileName", Function.identity());
    PropertyKey<String> PROFILE_AVATAR = new PropertyKey<>(PREFIX, "profileAvatar", Function.identity());
    PropertyKey<String> COLOR = new PropertyKey<>(PREFIX, "color", Function.identity());
    PropertyKey<String> LINKS = new PropertyKey<>(PREFIX, "links", Function.identity());
    PropertyKey<String> MENTIONS = new PropertyKey<>(PREFIX, "mentions", Function.identity());
}
