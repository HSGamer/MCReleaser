package me.hsgamer.mcreleaser.bundle;

import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.hscore.task.element.TaskPool;
import me.hsgamer.mcreleaser.core.platform.Platform;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;
import me.hsgamer.mcreleaser.core.util.StringUtil;
import me.hsgamer.mcreleaser.curseforge.CurseForgePlatform;
import me.hsgamer.mcreleaser.discord.DiscordPlatform;
import me.hsgamer.mcreleaser.github.GithubPlatform;
import me.hsgamer.mcreleaser.hangar.HangarPlatform;
import me.hsgamer.mcreleaser.modrinth.ModrinthPlatform;
import me.hsgamer.mcreleaser.voxelshop.VoxelShopPlatform;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class BundlePlatform implements Platform {
    private static final Map<String, Supplier<Platform>> PLATFORM_MAP = Map.ofEntries(
            Map.entry("github", GithubPlatform::new),
            Map.entry("modrinth", ModrinthPlatform::new),
            Map.entry("hangar", HangarPlatform::new),
            Map.entry("voxelshop", VoxelShopPlatform::new),
            Map.entry("curseforge", CurseForgePlatform::new),
            Map.entry("discord", DiscordPlatform::new)
    );

    private final boolean runSync;
    private final List<Platform> platforms;

    public BundlePlatform(String usingPlatforms, boolean runSync) {
        this.runSync = runSync;

        if (usingPlatforms.equalsIgnoreCase("all")) {
            platforms = PLATFORM_MAP.values()
                    .stream()
                    .map(Supplier::get)
                    .toList();
        } else {
            platforms = Stream.of(StringUtil.splitCommaOrSpace(usingPlatforms))
                    .map(PLATFORM_MAP::get)
                    .filter(Objects::nonNull)
                    .map(Supplier::get)
                    .toList();
        }
    }

    @Override
    public void prepare(SystemContext context) {
        platforms.forEach(platform -> platform.prepare(context));
    }

    @Override
    public Map<PropertyKey<?>, Boolean> getPropertyKeys() {
        Map<PropertyKey<?>, Boolean> propertyKeys = new LinkedHashMap<>();
        for (Platform platform : platforms) {
            platform.getPropertyKeys().forEach((key, required) -> propertyKeys.merge(key, required, Boolean::logicalOr));
        }
        return propertyKeys;
    }

    @Override
    public Optional<BatchRunnable> createUploadRunnable(SystemContext context) {
        if (platforms.isEmpty()) {
            return Optional.empty();
        }

        BatchRunnable batchRunnable = new BatchRunnable();

        TaskPool schedulePool = batchRunnable.getTaskPool(0);
        schedulePool.addLast(process -> {
            List<BatchRunnable> runnableList = platforms.stream()
                    .map(platform -> platform.createUploadRunnable(context))
                    .filter(Optional::isPresent)
                    .map(Optional::get)
                    .toList();
            process.getData().put("runnableList", runnableList);
            process.next();
        });

        TaskPool executePool = batchRunnable.getTaskPool(1);
        executePool.addLast(process -> {
            List<BatchRunnable> runnableList = process.getData().get("runnableList");
            if (runSync) {
                TaskPool pool = process.getCurrentTaskPool();
                runnableList.forEach(pool::addLast);
            } else {
                CompletableFuture<?>[] futures = runnableList.stream()
                        .map(CompletableFuture::runAsync)
                        .toArray(CompletableFuture[]::new);
                CompletableFuture.allOf(futures).whenComplete((ignored, throwable) -> {
                    if (throwable != null) {
                        context.getLogger(getClass()).error("Platform execution failed", throwable);
                    }
                    process.next();
                });
            }
        });

        return Optional.of(batchRunnable);
    }
}
