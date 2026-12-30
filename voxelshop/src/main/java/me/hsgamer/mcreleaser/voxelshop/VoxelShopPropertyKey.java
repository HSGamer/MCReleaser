package me.hsgamer.mcreleaser.voxelshop;

import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;

import java.util.function.Function;

public interface VoxelShopPropertyKey {
    String PREFIX = "voxelshop";
    String POLYMART_PREFIX = "polymart";

    PropertyKey<String> KEY = new PropertyKey<>(PREFIX, "key", new PropertyKey<>(POLYMART_PREFIX, "key", Function.identity()));
    PropertyKey<String> RESOURCE = new PropertyKey<>(PREFIX, "resource", new PropertyKey<>(POLYMART_PREFIX, "resource", Function.identity()));
    PropertyKey<String> TAG = new PropertyKey<>(PREFIX, "tag", new PropertyKey<>(POLYMART_PREFIX, "tag", Function.identity()));
    PropertyKey<FileBundle> FILES = new PropertyKey<>(PREFIX, "files", CommonPropertyKey.FILES);
}
