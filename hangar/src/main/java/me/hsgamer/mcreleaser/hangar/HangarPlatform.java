package me.hsgamer.mcreleaser.hangar;

import com.github.mizosoft.methanol.MediaType;
import com.github.mizosoft.methanol.Methanol;
import com.github.mizosoft.methanol.MultipartBodyPublisher;
import com.github.mizosoft.methanol.MutableRequest;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.hscore.task.element.TaskPool;
import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.platform.Platform;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;
import me.hsgamer.mcreleaser.core.property.SystemContext.Logger;
import me.hsgamer.mcreleaser.core.util.StringUtil;
import me.hsgamer.mcreleaser.hangar.model.ApiSession;
import me.hsgamer.mcreleaser.hangar.model.VersionUpload;
import me.hsgamer.mcreleaser.version.MinecraftVersionFetcher;
import me.hsgamer.mcreleaser.version.VersionTypeFilter;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

public class HangarPlatform implements Platform {
    private final String baseUrl = "https://hangar.papermc.io/api/v1";

    private static Methanol createClient() {
        return Methanol.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(30))
                .requestTimeout(Duration.ofMinutes(2))
                .build();
    }

    @Override
    public Map<PropertyKey<?>, Boolean> getPropertyKeys() {
        return Map.ofEntries(
                Map.entry(HangarPropertyKey.KEY, true),
                Map.entry(HangarPropertyKey.PROJECT, true),
                Map.entry(HangarPropertyKey.CHANNEL, false),
                Map.entry(HangarPropertyKey.PLATFORM, true),
                Map.entry(HangarPropertyKey.GAME_VERSIONS, true),
                Map.entry(HangarPropertyKey.DEPENDENCIES, false),
                Map.entry(HangarPropertyKey.FILES, true)
        );
    }

    @Override
    public Optional<BatchRunnable> createUploadRunnable(SystemContext context) {
        Logger logger = context.getLogger(getClass());
        if (!getMissingPropertyKeys(context).isEmpty()) {
            return Optional.empty();
        }
        FileBundle fileBundle = context.getRequired(HangarPropertyKey.FILES);

        Gson gson = new Gson();

        BatchRunnable batchRunnable = new BatchRunnable();
        TaskPool connectPool = batchRunnable.getTaskPool(0);
        connectPool.addLast(process -> {
            String key = context.getRequired(HangarPropertyKey.KEY);

            try (Methanol client = createClient()) {
                MutableRequest tokenRequest = MutableRequest.POST(baseUrl + "/authenticate?apiKey=" + key, HttpRequest.BodyPublishers.noBody());
                HttpResponse<String> response = client.send(tokenRequest, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    logger.error("Failed to get token: {}", response.statusCode());
                    process.complete();
                    return;
                }
                try {
                    ApiSession apiSession = gson.fromJson(response.body(), ApiSession.class);
                    if (apiSession == null) {
                        process.complete();
                        return;
                    }
                    process.getData().put("token", apiSession.token());
                    logger.info("Got token");
                    process.next();
                } catch (Exception e) {
                    logger.error("Failed to get token", e);
                    process.complete();
                }
            } catch (Exception e) {
                logger.error("Failed to get token", e);
                process.complete();
            }
        });

        TaskPool preparePool = batchRunnable.getTaskPool(1);
        preparePool.addLast(process -> {
            List<String> gameVersions = Arrays.asList(StringUtil.splitSpace(context.getRequired(HangarPropertyKey.GAME_VERSIONS)));
            MinecraftVersionFetcher.normalizeVersions(gameVersions, VersionTypeFilter.RELEASE).whenComplete((versions, throwable) -> {
                if (throwable != null) {
                    logger.error("Failed to fetch version", throwable);
                    process.complete();
                    return;
                }

                process.getData().put("versions", versions);
                logger.info("Prepared versions");
                process.next();
            });

        });
        preparePool.addLast(process -> {
            String channel = context.get(HangarPropertyKey.CHANNEL, "Release");

            StringBuilder descriptionBuilder = new StringBuilder();
            String nameValue = context.getRequired(CommonPropertyKey.NAME);
            String descriptionValue = context.getRequired(CommonPropertyKey.DESCRIPTION);
            String versionValue = context.getRequired(CommonPropertyKey.VERSION);
            if (!Objects.equals(nameValue, versionValue)) {
                descriptionBuilder.append("# Name: ").append(nameValue).append("\n\n");
            }
            descriptionBuilder.append(descriptionValue);

            String finalDescription = descriptionBuilder.toString();

            String platformValue = context.getRequired(HangarPropertyKey.PLATFORM);
            VersionUpload.Platform hangarPlatform;
            try {
                hangarPlatform = VersionUpload.Platform.valueOf(platformValue.toUpperCase());
            } catch (IllegalArgumentException e) {
                logger.error("Invalid platform: " + platformValue, e);
                process.complete();
                return;
            }

            List<String> gameVersionValue = process.getData().get("versions");

            Map<VersionUpload.Platform, List<String>> platformDependencies = Map.of(hangarPlatform, gameVersionValue);

            List<VersionUpload.PluginDependency> pluginDependencies;
            String dependenciesValue = context.get(HangarPropertyKey.DEPENDENCIES);
            if (dependenciesValue != null) {
                TypeToken<List<VersionUpload.PluginDependency>> typeToken = new TypeToken<>() {
                };
                try {
                    pluginDependencies = gson.fromJson(dependenciesValue, typeToken.getType());
                } catch (Exception e) {
                    logger.error("Invalid dependencies", e);
                    process.complete();
                    return;
                }
            } else {
                pluginDependencies = Collections.emptyList();
            }

            List<VersionUpload.MultipartFileOrUrl> files = List.of(new VersionUpload.MultipartFileOrUrl(List.of(hangarPlatform), null));

            VersionUpload versionUpload = new VersionUpload(
                    versionValue,
                    Map.of(hangarPlatform, pluginDependencies),
                    platformDependencies,
                    finalDescription,
                    files,
                    channel
            );

            process.getData().put("versionUpload", versionUpload);
            logger.info("Prepared version");
            process.next();
        });

        TaskPool uploadPool = batchRunnable.getTaskPool(2);
        uploadPool.addLast(process -> {
            String token = process.getData().get("token");
            VersionUpload versionUpload = process.getData().get("versionUpload");
            String project = context.getRequired(HangarPropertyKey.PROJECT);

            try (Methanol client = createClient()) {
                MultipartBodyPublisher body = MultipartBodyPublisher.newBuilder()
                        .formPart("versionUpload", null, HttpRequest.BodyPublishers.ofString(gson.toJson(versionUpload)), MediaType.APPLICATION_JSON)
                        .filePart("files", fileBundle.primaryFile().toPath(), MediaType.APPLICATION_OCTET_STREAM)
                        .build();
                MutableRequest request = MutableRequest.POST(baseUrl + "/projects/" + project + "/upload", body)
                        .header("Authorization", "Bearer " + token)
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
