package me.hsgamer.mcreleaser.voxelshop;

import com.github.mizosoft.methanol.MediaType;
import com.github.mizosoft.methanol.Methanol;
import com.github.mizosoft.methanol.MultipartBodyPublisher;
import com.github.mizosoft.methanol.MutableRequest;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.hscore.task.element.TaskPool;
import me.hsgamer.mcreleaser.core.file.FileBundle;
import me.hsgamer.mcreleaser.core.platform.Platform;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;
import me.hsgamer.mcreleaser.core.property.SystemContext.Logger;
import me.hsgamer.mcreleaser.renderer.html.MarkdownToHTMLConverter;

import java.io.File;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

public class VoxelShopPlatform implements Platform {
    private static Methanol createClient() {
        return Methanol.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(30))
                .requestTimeout(Duration.ofMinutes(2))
                .build();
    }

    private record UpdateRequest(
            @SerializedName("api_key") String apiKey,
            String product,
            String version,
            @SerializedName("file_name") String fileName,
            String tag,
            @SerializedName("update_title") String updateTitle,
            @SerializedName("update_description") String updateDescription) {
    }

    private record UpdateResponse(UploadContainer response) {
    }

    private record UploadContainer(Upload upload) {
    }

    private record Upload(String url) {
    }

    @Override
    public Map<PropertyKey<?>, Boolean> getPropertyKeys() {
        return Map.ofEntries(
                Map.entry(VoxelShopPropertyKey.KEY, true),
                Map.entry(VoxelShopPropertyKey.RESOURCE, true),
                Map.entry(VoxelShopPropertyKey.TAG, false),
                Map.entry(VoxelShopPropertyKey.FILES, true)
        );
    }

    @Override
    public Optional<BatchRunnable> createUploadRunnable(SystemContext context) {
        Logger logger = context.getLogger(getClass());
        if (!getMissingPropertyKeys(context).isEmpty()) {
            return Optional.empty();
        }
        FileBundle fileBundle = context.getRequired(VoxelShopPropertyKey.FILES);

        BatchRunnable batchRunnable = new BatchRunnable();
        TaskPool preparePool = batchRunnable.getTaskPool(1);
        preparePool.addLast(process -> {
            String updateTitle = context.get(CommonPropertyKey.NAME);
            if (updateTitle != null && updateTitle.isEmpty()) {
                updateTitle = null;
            }

            String updateDescription;
            try {
                updateDescription = MarkdownToHTMLConverter.convert(context.getRequired(CommonPropertyKey.DESCRIPTION));
            } catch (Exception e) {
                logger.error("Failed to convert description", e);
                process.complete();
                return;
            }

            UpdateRequest request = new UpdateRequest(
                    context.getRequired(VoxelShopPropertyKey.KEY),
                    context.getRequired(VoxelShopPropertyKey.RESOURCE),
                    context.getRequired(CommonPropertyKey.VERSION),
                    fileBundle.primaryFile().getName(),
                    context.get(VoxelShopPropertyKey.TAG, "release"),
                    updateTitle,
                    updateDescription
            );
            process.getData().put("request", request);
            process.getData().put("file", fileBundle.primaryFile());
            logger.info("Prepared update request");
            process.next();
        });

        TaskPool uploadPool = batchRunnable.getTaskPool(2);
        uploadPool.addLast(process -> {
            UpdateRequest updateRequest = process.getData().get("request");
            Gson gson = new Gson();

            try (Methanol client = createClient()) {
                MutableRequest request = MutableRequest.POST("https://api.voxel.shop/v1/doPostUpdate", HttpRequest.BodyPublishers.ofString(gson.toJson(updateRequest)))
                        .header("Content-Type", "application/json");
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    logger.error("Failed to post update: {} - {}", response.statusCode(), response.body());
                    process.complete();
                    return;
                }

                try {
                    UpdateResponse updateResponse = gson.fromJson(response.body(), UpdateResponse.class);
                    String uploadUrl = updateResponse.response().upload().url();
                    process.getData().put("uploadUrl", uploadUrl);
                    logger.info("Posted update successfully");
                    process.next();
                } catch (Exception e) {
                    logger.error("Failed to parse upload response", e);
                    process.complete();
                }
            } catch (Exception e) {
                logger.error("Failed to post update", e);
                process.complete();
            }
        });

        uploadPool.addLast(process -> {
            String uploadUrl = process.getData().get("uploadUrl");

            try (Methanol client = createClient()) {
                File file = process.getData().get("file");
                MultipartBodyPublisher body = MultipartBodyPublisher.newBuilder()
                        .filePart("file", file.toPath(), MediaType.APPLICATION_OCTET_STREAM)
                        .build();
                MutableRequest uploadRequest = MutableRequest.PUT(uploadUrl, body)
                        .header("Content-Type", body.mediaType().toString());
                HttpResponse<String> response = client.send(uploadRequest, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200 && response.statusCode() != 204) {
                    logger.error("Failed to upload file: {} - {}", response.statusCode(), response.body());
                } else {
                    logger.info("Uploaded file successfully");
                }
                process.complete();
            } catch (Exception e) {
                logger.error("Failed to upload file", e);
                process.complete();
            }
        });

        return Optional.of(batchRunnable);
    }
}
