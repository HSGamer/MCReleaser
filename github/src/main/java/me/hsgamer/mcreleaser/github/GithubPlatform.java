package me.hsgamer.mcreleaser.github;

import com.github.mizosoft.methanol.Methanol;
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

import java.io.File;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

public class GithubPlatform implements Platform {
    private static final String API_BASE = "https://api.github.com";
    private static final String UPLOAD_BASE = "https://uploads.github.com";

    private record ReleaseRequest(
            @SerializedName("tag_name") String tagName,
            String name,
            String body,
            boolean draft,
            boolean prerelease) {
    }

    private record ReleaseResponse(
            long id,
            @SerializedName("upload_url") String uploadUrl,
            @SerializedName("html_url") String htmlUrl) {
    }

    private String getVersionFromRef(String tagReference) {
        return tagReference.replace("refs/tags/", "");
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static MutableRequest withGitHubHeaders(MutableRequest request, String token) {
        return request
                .header("Authorization", "token " + token)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "MCReleaser");
    }

    @Override
    public void prepare(SystemContext context) {
        String ref = context.get(GithubPropertyKey.REF);
        if (ref == null) {
            return;
        }
        String version = getVersionFromRef(ref);
        context.setDefault(CommonPropertyKey.VERSION, version);
        context.setDefault(CommonPropertyKey.NAME, version);
    }

    @Override
    public List<PropertyKey<?>> getRequiredPropertyKeys() {
        return List.of(GithubPropertyKey.TOKEN, GithubPropertyKey.REPOSITORY, GithubPropertyKey.REF);
    }

    @SuppressWarnings("resource") // Methanol is only AutoCloseable on Java 21+, project targets Java 17
    @Override
    public Optional<BatchRunnable> createUploadRunnable(SystemContext context) {
        Logger logger = context.getLogger(getClass());
        FileBundle fileBundle = context.getRequired(GithubPropertyKey.FILES);
        if (!getMissingPropertyKeys(context).isEmpty()) {
            return Optional.empty();
        }

        Gson gson = new Gson();
        BatchRunnable runnable = new BatchRunnable();

        TaskPool preparePool = runnable.getTaskPool(0);
        preparePool.addLast(process -> {
            Methanol client = Methanol.create();
            process.getData().put("client", client);
            logger.info("Prepared client");
            process.next();
        });

        TaskPool releasePool = runnable.getTaskPool(1);
        releasePool.addLast(process -> {
            Methanol client = process.getData().get("client");
            String token = context.getRequired(GithubPropertyKey.TOKEN);
            String repository = context.getRequired(GithubPropertyKey.REPOSITORY);
            String tagName = getVersionFromRef(context.getRequired(GithubPropertyKey.REF));
            if (repository.split("/", -1).length != 2) {
                logger.error("Failed to get the repository: Repository name must be in format owner/repo");
                process.complete();
                return;
            }
            try {
                MutableRequest getRequest = withGitHubHeaders(
                        MutableRequest.GET(API_BASE + "/repos/" + repository + "/releases/tags/" + encode(tagName)),
                        token
                );
                HttpResponse<String> getResponse = client.send(getRequest, HttpResponse.BodyHandlers.ofString());
                ReleaseResponse release;
                if (getResponse.statusCode() == 200) {
                    release = gson.fromJson(getResponse.body(), ReleaseResponse.class);
                    logger.info("Release already exists");
                } else if (getResponse.statusCode() == 404) {
                    ReleaseRequest body = new ReleaseRequest(
                            tagName,
                            context.getRequired(CommonPropertyKey.NAME),
                            context.getRequired(CommonPropertyKey.DESCRIPTION),
                            context.get(GithubPropertyKey.DRAFT, false),
                            context.get(GithubPropertyKey.PRERELEASE, false)
                    );

                    MutableRequest createRequest = withGitHubHeaders(
                            MutableRequest.POST(API_BASE + "/repos/" + repository + "/releases", HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                                    .header("Content-Type", "application/json"),
                            token
                    );
                    HttpResponse<String> createResponse = client.send(createRequest, HttpResponse.BodyHandlers.ofString());
                    if (createResponse.statusCode() < 200 || createResponse.statusCode() >= 300) {
                        logger.error("Failed to create the release: {} - {}", createResponse.statusCode(), createResponse.body());
                        process.complete();
                        return;
                    }
                    release = gson.fromJson(createResponse.body(), ReleaseResponse.class);
                    logger.info("Release created");
                } else {
                    logger.error("Failed to get the release: {} - {}", getResponse.statusCode(), getResponse.body());
                    process.complete();
                    return;
                }

                if (release == null) {
                    logger.error("Failed to parse the release response");
                    process.complete();
                    return;
                }
                process.getData().put("release", release);
                process.next();
            } catch (Exception e) {
                logger.error("Failed to create the release", e);
                process.complete();
            }
        });

        TaskPool uploadPool = runnable.getTaskPool(2);
        uploadPool.addLast(process -> {
            Methanol client = process.getData().get("client");
            String token = context.getRequired(GithubPropertyKey.TOKEN);
            String repository = context.getRequired(GithubPropertyKey.REPOSITORY);
            ReleaseResponse release = process.getData().get("release");
            try {
                String uploadUrl = release.uploadUrl();
                if (uploadUrl != null) {
                    int templateIndex = uploadUrl.indexOf('{');
                    if (templateIndex >= 0) {
                        uploadUrl = uploadUrl.substring(0, templateIndex);
                    }
                } else {
                    uploadUrl = UPLOAD_BASE + "/repos/" + repository + "/releases/" + release.id() + "/assets";
                }

                for (File file : fileBundle.allFiles()) {
                    MutableRequest uploadRequest = withGitHubHeaders(
                            MutableRequest.POST(uploadUrl + "?name=" + encode(file.getName()), HttpRequest.BodyPublishers.ofFile(file.toPath()))
                                    .header("Content-Type", "application/octet-stream"),
                            token
                    );
                    HttpResponse<String> uploadResponse = client.send(uploadRequest, HttpResponse.BodyHandlers.ofString());
                    if (uploadResponse.statusCode() < 200 || uploadResponse.statusCode() >= 300) {
                        logger.error("Failed to upload the file: {} - {}", uploadResponse.statusCode(), uploadResponse.body());
                        process.complete();
                        return;
                    }
                    logger.info("File uploaded: {}", file.getName());
                }

                logger.info("All files uploaded");
                if (release.htmlUrl() != null) {
                    logger.info("Release URL: {}", release.htmlUrl());
                }
                process.next();
            } catch (Exception e) {
                logger.error("Failed to upload the file", e);
                process.complete();
            }
        });

        return Optional.of(runnable);
    }
}
