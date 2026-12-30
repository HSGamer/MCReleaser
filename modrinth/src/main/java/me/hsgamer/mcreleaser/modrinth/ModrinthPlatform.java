package me.hsgamer.mcreleaser.modrinth;

import com.github.mizosoft.methanol.MediaType;
import com.github.mizosoft.methanol.Methanol;
import com.github.mizosoft.methanol.MultipartBodyPublisher;
import com.github.mizosoft.methanol.MutableRequest;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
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

import java.io.File;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public class ModrinthPlatform implements Platform {
    private static Methanol createClient() {
        return Methanol.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(30))
                .requestTimeout(Duration.ofMinutes(2))
                .build();
    }

    private record VersionRequest(
            @SerializedName("project_id") String projectId,
            boolean featured,
            String name,
            String changelog,
            @SerializedName("version_number") String versionNumber,
            @SerializedName("version_type") String versionType,
            JsonArray dependencies,
            List<String> loaders,
            @SerializedName("game_versions") List<String> gameVersions,
            @SerializedName("file_parts") List<String> fileParts,
            @SerializedName("primary_file") String primaryFile) {
    }

    private record VersionResponse(String id) {
    }

    @Override
    public Map<PropertyKey<?>, Boolean> getPropertyKeys() {
        return Map.ofEntries(
                Map.entry(ModrinthPropertyKey.TOKEN, true),
                Map.entry(ModrinthPropertyKey.PROJECT, true),
                Map.entry(ModrinthPropertyKey.VERSION_TYPE, false),
                Map.entry(ModrinthPropertyKey.GAME_VERSIONS, true),
                Map.entry(ModrinthPropertyKey.GAME_VERSION_TYPE, false),
                Map.entry(ModrinthPropertyKey.FEATURED, false),
                Map.entry(ModrinthPropertyKey.LOADERS, true),
                Map.entry(ModrinthPropertyKey.DEPENDENCIES, false),
                Map.entry(ModrinthPropertyKey.ENDPOINT, false),
                Map.entry(ModrinthPropertyKey.FILES, true)
        );
    }

    @Override
    public Optional<BatchRunnable> createUploadRunnable(SystemContext context) {
        Logger logger = context.getLogger(getClass());
        if (!getMissingPropertyKeys(context).isEmpty()) {
            return Optional.empty();
        }
        FileBundle fileBundle = context.getRequired(ModrinthPropertyKey.FILES);

        Gson gson = new Gson();

        BatchRunnable batchRunnable = new BatchRunnable();

        TaskPool requestPool = batchRunnable.getTaskPool(1);
        requestPool.addLast(process -> {
            List<String> gameVersionFilters = Arrays.asList(StringUtil.splitSpace(context.getRequired(ModrinthPropertyKey.GAME_VERSIONS)));
            VersionTypeFilter gameVersionTypeFilter = VersionTypeFilter.RELEASE;
            String gameVersionTypeValue = context.get(ModrinthPropertyKey.GAME_VERSION_TYPE);
            if (gameVersionTypeValue != null) {
                try {
                    gameVersionTypeFilter = VersionTypeFilter.valueOf(gameVersionTypeValue.toUpperCase());
                } catch (IllegalArgumentException e) {
                    logger.error("Invalid version type: {}", gameVersionTypeValue, e);
                    process.complete();
                    return;
                }
            }
            MinecraftVersionFetcher.fetchVersionIds(gameVersionFilters, gameVersionTypeFilter).whenComplete((versionIds, throwable) -> {
                if (throwable != null) {
                    logger.error("Failed to fetch version ids", throwable);
                    process.complete();
                    return;
                }
                process.getData().put("versionIds", versionIds);
                logger.info("The version ids are ready");
                process.next();
            });
        });
        requestPool.addLast(process -> {
            try {
                JsonArray dependencies;
                String dependenciesValue = context.get(ModrinthPropertyKey.DEPENDENCIES);
                if (dependenciesValue != null) {
                    dependencies = gson.fromJson(dependenciesValue, JsonArray.class);
                } else {
                    dependencies = new JsonArray();
                }

                List<String> loaders = Arrays.asList(StringUtil.splitSpace(context.getRequired(ModrinthPropertyKey.LOADERS)));
                process.getData().put("loaders", loaders);

                List<String> gameVersions = process.getData().get("versionIds");
                List<String> fileParts = fileBundle.allFiles().stream().map(File::getName).collect(Collectors.toList());
                VersionRequest request = new VersionRequest(
                        context.getRequired(ModrinthPropertyKey.PROJECT),
                        context.get(ModrinthPropertyKey.FEATURED, true),
                        context.getRequired(CommonPropertyKey.NAME),
                        context.getRequired(CommonPropertyKey.DESCRIPTION),
                        context.getRequired(CommonPropertyKey.VERSION),
                        context.get(ModrinthPropertyKey.VERSION_TYPE, "release").toLowerCase(),
                        dependencies,
                        loaders,
                        gameVersions,
                        fileParts,
                        fileBundle.primaryFile() != null ? fileBundle.primaryFile().getName() : null
                );
                process.getData().put("request", request);
                logger.info("The request is ready");
                process.next();
            } catch (Exception e) {
                logger.error("Invalid dependencies", e);
                process.complete();
            }
        });

        TaskPool uploadPool = batchRunnable.getTaskPool(3);
        uploadPool.addLast(process -> {
            String baseUrl;
            if (context.get(ModrinthPropertyKey.ENDPOINT, "production").equalsIgnoreCase("staging")) {
                logger.info("Use staging endpoint");
                baseUrl = "https://staging-api.modrinth.com";
            } else {
                baseUrl = "https://api.modrinth.com";
            }
            String url = baseUrl + "/v2/version";
            String token = context.getRequired(ModrinthPropertyKey.TOKEN);
            String userAgent = context.getRequired(CommonPropertyKey.NAME) + "/" + context.getRequired(CommonPropertyKey.VERSION);

            VersionRequest request = process.getData().get("request");

            try (Methanol client = createClient()) {
                MultipartBodyPublisher.Builder builder = MultipartBodyPublisher.newBuilder();
                builder.formPart("data", null, HttpRequest.BodyPublishers.ofString(gson.toJson(request)), MediaType.APPLICATION_JSON);
                for (File file : fileBundle.allFiles()) {
                    try {
                        builder.filePart(file.getName(), file.toPath(), MediaType.APPLICATION_OCTET_STREAM);
                    } catch (Exception e) {
                        logger.warn("Failed to add file", e);
                    }
                }
                MultipartBodyPublisher body = builder.build();
                MutableRequest post = MutableRequest.POST(url, body)
                        .header("Authorization", token)
                        .header("User-Agent", userAgent)
                        .header("Accept", "application/json")
                        .header("Content-Type", body.mediaType().toString());
                HttpResponse<String> response = client.send(post, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    throw new IOException("Execute not successful. Got: " + response.statusCode() + " " + response.body());
                }
                try {
                    VersionResponse versionDto = gson.fromJson(response.body(), VersionResponse.class);
                    logger.info("Uploaded the version: {}", versionDto.id());
                } catch (Exception e) {
                    throw new IOException("Failed to parse response", e);
                }
            } catch (Exception e) {
                logger.warn("Failed to upload the version", e);
            }

            process.complete();
        });

        return Optional.of(batchRunnable);
    }
}
