package me.hsgamer.mcreleaser.curseforge;

import com.github.mizosoft.methanol.MediaType;
import com.github.mizosoft.methanol.Methanol;
import com.github.mizosoft.methanol.MultipartBodyPublisher;
import com.github.mizosoft.methanol.MutableRequest;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;
import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.hscore.task.element.TaskPool;
import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.platform.Platform;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;
import me.hsgamer.mcreleaser.core.property.SystemContext.Logger;
import me.hsgamer.mcreleaser.core.util.StringUtil;
import me.hsgamer.mcreleaser.version.MinecraftVersionFetcher;
import me.hsgamer.mcreleaser.version.VersionTypeFilter;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

public class CurseForgePlatform implements Platform {
    private static Methanol createClient() {
        return Methanol.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(30))
                .requestTimeout(Duration.ofMinutes(2))
                .build();
    }

    private record VersionType(String slug, int id) {
    }

    private record GameVersion(String name, int id, @SerializedName("gameVersionTypeID") int gameVersionTypeId) {
    }

    private record Relations(JsonElement projects) {
    }

    private record Metadata(
            String changelog,
            String changelogType,
            String displayName,
            String releaseType,
            List<Integer> gameVersions,
            Boolean isMarkedForManualRelease,
            Relations relations) {
    }

    @Override
    public Map<PropertyKey<?>, Boolean> getPropertyKeys() {
        return Map.ofEntries(
                Map.entry(CurseForgePropertyKey.TOKEN, true),
                Map.entry(CurseForgePropertyKey.PROJECT, true),
                Map.entry(CurseForgePropertyKey.TYPE, false),
                Map.entry(CurseForgePropertyKey.RELEASE_TYPE, false),
                Map.entry(CurseForgePropertyKey.GAME_VERSIONS, false),
                Map.entry(CurseForgePropertyKey.RELATIONS, false),
                Map.entry(CurseForgePropertyKey.MOD_LOADERS, false),
                Map.entry(CurseForgePropertyKey.JAVA_VERSION, false),
                Map.entry(CurseForgePropertyKey.ENVIRONMENT, false),
                Map.entry(CurseForgePropertyKey.MANUAL, false),
                Map.entry(CurseForgePropertyKey.FILES, true)
        );
    }

    @Override
    public Optional<BatchRunnable> createUploadRunnable(SystemContext context) {
        Logger logger = context.getLogger(getClass());
        if (!getMissingPropertyKeys(context).isEmpty()) {
            return Optional.empty();
        }
        FileBundle fileBundle = context.getRequired(CurseForgePropertyKey.FILES);

        Gson gson = new Gson();

        BatchRunnable batchRunnable = new BatchRunnable();

        TaskPool setupPool = batchRunnable.getTaskPool(2);
        String type = context.get(CurseForgePropertyKey.TYPE, "minecraft");
        if (type.equalsIgnoreCase("minecraft")) {
            setupPool.addLast(process -> {
                String endpoint = "https://minecraft.curseforge.com";
                process.getData().put("endpoint", endpoint);

                List<Integer> gameVersions = new ArrayList<>();
                process.getData().put("gameVersions", gameVersions);

                try (Methanol client = createClient()) {
                    MutableRequest versionTypesEndpoint = MutableRequest.GET(endpoint + "/api/game/version-types")
                            .header("X-Api-Token", context.getRequired(CurseForgePropertyKey.TOKEN));
                    HttpResponse<String> versionTypesResponse = client.send(versionTypesEndpoint, HttpResponse.BodyHandlers.ofString());
                    if (versionTypesResponse.statusCode() != 200) {
                        logger.error("Failed to get version types: {}", versionTypesResponse.statusCode());
                        process.complete();
                        return;
                    }
                    VersionType[] versionTypes;
                    try {
                        versionTypes = gson.fromJson(versionTypesResponse.body(), VersionType[].class);
                    } catch (Exception e) {
                        logger.error("Failed to get version types", e);
                        process.complete();
                        return;
                    }
                    if (versionTypes == null) {
                        process.complete();
                        return;
                    }

                    MutableRequest versionsEndpoint = MutableRequest.GET(endpoint + "/api/game/versions")
                            .header("X-Api-Token", context.getRequired(CurseForgePropertyKey.TOKEN));
                    HttpResponse<String> versionsResponse = client.send(versionsEndpoint, HttpResponse.BodyHandlers.ofString());
                    if (versionsResponse.statusCode() != 200) {
                        logger.error("Failed to get version: {}", versionsResponse.statusCode());
                        process.complete();
                        return;
                    }
                    GameVersion[] versions;
                    try {
                        versions = gson.fromJson(versionsResponse.body(), GameVersion[].class);
                    } catch (Exception e) {
                        logger.error("Failed to get version", e);
                        process.complete();
                        return;
                    }
                    if (versions == null) {
                        process.complete();
                        return;
                    }

                    BiConsumer<String, String> addToGameVersions = (versionName, typeSlug) -> {
                        Set<Integer> versionTypeIds = Arrays.stream(versionTypes)
                                .filter(versionType -> {
                                    String slug = versionType.slug();
                                    if (typeSlug.equalsIgnoreCase("minecraft")) {
                                        return slug.startsWith("minecraft");
                                    } else {
                                        return typeSlug.equalsIgnoreCase(slug);
                                    }
                                })
                                .map(VersionType::id)
                                .collect(Collectors.toSet());
                        Arrays.stream(versions)
                                .filter(version -> versionName.equalsIgnoreCase(version.name()))
                                .filter(version -> versionTypeIds.contains(version.gameVersionTypeId()))
                                .forEach(version -> {
                                    logger.info("Added version {} ({})", version.id(), version.name());
                                    gameVersions.add(version.id());
                                });
                    };
                    process.getData().put("addToGameVersions", addToGameVersions);
                    process.next();
                } catch (Exception e) {
                    logger.error("Failed to get version types", e);
                    process.complete();
                }
            });
            String gameVersionsValue = context.get(CurseForgePropertyKey.GAME_VERSIONS);
            if (gameVersionsValue != null) {
                setupPool.addLast(process -> {
                    List<String> gameVersions = Arrays.asList(StringUtil.splitSpace(gameVersionsValue));
                    BiConsumer<String, String> addToGameVersions = process.getData().get("addToGameVersions");
                    MinecraftVersionFetcher.normalizeVersions(gameVersions, VersionTypeFilter.RELEASE).whenComplete((versions, throwable) -> {
                        if (throwable != null) {
                            logger.error("Failed to fetch version", throwable);
                            process.complete();
                            return;
                        }

                        for (String gameVersion : versions) {
                            addToGameVersions.accept(gameVersion, "minecraft");
                        }
                        process.next();
                    });
                });
            }
            String modLoadersValue = context.get(CurseForgePropertyKey.MOD_LOADERS);
            if (modLoadersValue != null) {
                setupPool.addLast(process -> {
                    BiConsumer<String, String> addToGameVersions = process.getData().get("addToGameVersions");
                    String[] modLoaders = StringUtil.splitSpace(modLoadersValue);
                    for (String modLoader : modLoaders) {
                        addToGameVersions.accept(modLoader, "modloader");
                    }
                    process.next();
                });
            }
            String environmentValue = context.get(CurseForgePropertyKey.ENVIRONMENT);
            if (environmentValue != null) {
                setupPool.addLast(process -> {
                    BiConsumer<String, String> addToGameVersions = process.getData().get("addToGameVersions");
                    for (String environment : StringUtil.splitSpace(environmentValue)) {
                        addToGameVersions.accept(environment, "environment");
                    }
                    process.next();
                });
            }
            String javaVersion = context.get(CurseForgePropertyKey.JAVA_VERSION);
            if (javaVersion != null) {
                setupPool.addLast(process -> {
                    BiConsumer<String, String> addToGameVersions = process.getData().get("addToGameVersions");
                    addToGameVersions.accept("Java " + javaVersion, "java");
                    process.next();
                });
            }
        } else if (type.equalsIgnoreCase("hytale")) {
            setupPool.addLast(process -> {
                String endpoint = "https://legacy.curseforge.com";
                List<Integer> gameVersions = Collections.singletonList(14284);
                process.getData().put("gameVersions", gameVersions);
                process.getData().put("endpoint", endpoint);
                process.next();
            });
        } else {
            logger.error("Unknown platform type. Supported types: MINECRAFT, HYTALE");
            return Optional.empty();
        }

        TaskPool metadataPool = batchRunnable.getTaskPool(3);
        metadataPool.addLast(process -> {
            List<Integer> gameVersions = process.getData().get("gameVersions");
            Boolean manual = context.get(CurseForgePropertyKey.MANUAL);

            Relations relations = null;
            String relationsValue = context.get(CurseForgePropertyKey.RELATIONS);
            if (relationsValue != null) {
                try {
                    relations = new Relations(gson.fromJson(relationsValue, JsonArray.class));
                } catch (Exception e) {
                    logger.error("Invalid relations", e);
                    process.complete();
                    return;
                }
            }

            Metadata metadata = new Metadata(
                    context.getRequired(CommonPropertyKey.DESCRIPTION),
                    "markdown",
                    context.getRequired(CommonPropertyKey.NAME),
                    context.get(CurseForgePropertyKey.RELEASE_TYPE, "release").toLowerCase(Locale.ROOT),
                    gameVersions,
                    manual,
                    relations
            );

            process.getData().put("metadata", metadata);
            logger.info("Prepared metadata");
            process.next();
        });

        TaskPool uploadPool = batchRunnable.getTaskPool(4);
        uploadPool.addLast(process -> {
            String endpoint = process.getData().get("endpoint");
            Metadata metadata = process.getData().get("metadata");
            String project = context.getRequired(CurseForgePropertyKey.PROJECT);

            try (Methanol client = createClient()) {
                MultipartBodyPublisher body = MultipartBodyPublisher.newBuilder()
                        .formPart("metadata", null, HttpRequest.BodyPublishers.ofString(gson.toJson(metadata)), MediaType.APPLICATION_JSON)
                        .filePart("file", fileBundle.primaryFile().toPath(), MediaType.APPLICATION_OCTET_STREAM)
                        .build();
                MutableRequest request = MutableRequest.POST(endpoint + "/api/projects/" + project + "/upload-file", body)
                        .header("X-Api-Token", context.getRequired(CurseForgePropertyKey.TOKEN))
                        .header("Content-Type", body.mediaType().toString());

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    logger.error("Failed to upload version: {} - {}", response.statusCode(), response.body());
                } else {
                    logger.info("Uploaded version");
                }
                process.complete();
            } catch (Exception e) {
                logger.error("Failed to upload version", e);
                process.complete();
            }
        });

        return Optional.of(batchRunnable);
    }
}
