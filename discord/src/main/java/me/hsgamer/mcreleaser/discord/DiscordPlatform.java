package me.hsgamer.mcreleaser.discord;

import com.github.mizosoft.methanol.Methanol;
import com.github.mizosoft.methanol.MutableRequest;
import com.google.gson.*;
import com.google.gson.annotations.SerializedName;
import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.mcreleaser.core.platform.Platform;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;
import me.hsgamer.mcreleaser.core.property.SystemContext.Logger;
import me.hsgamer.mcreleaser.core.util.StringUtil;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class DiscordPlatform implements Platform {
    private final Gson gson = new Gson();

    private static Methanol createClient() {
        return Methanol.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(30))
                .requestTimeout(Duration.ofMinutes(2))
                .build();
    }

    private record DefaultMessage(
            String content,
            String username,
            @SerializedName("avatar_url") String avatarUrl,
            List<Embed> embeds) {
    }

    private record Embed(String title, String description, int color, List<Field> fields, Footer footer) {
    }

    private record Field(String name, String value) {
    }

    private record Footer(String text) {
    }

    static String formatDescription(String description) {
        // Discord treats newlines as line breaks and renders CommonMark hard-break backslashes literally
        return description.replace("\\\r\n", "\n").replace("\\\n", "\n");
    }

    private DefaultMessage getDefaultMessage(SystemContext context, Logger logger) {
        String project = context.get(CommonPropertyKey.PROJECT, "");
        String version = context.get(CommonPropertyKey.VERSION, "");

        StringBuilder contentBuilder = new StringBuilder();
        String mentionsValue = context.get(DiscordPropertyKey.MENTIONS);
        if (mentionsValue != null) {
            String[] mentions = StringUtil.splitCommaOrSpace(mentionsValue);
            boolean hasMentions = false;
            for (String id : mentions) {
                id = id.trim();
                if (id.isEmpty()) continue;
                contentBuilder.append("<@&").append(id).append("> ");
                hasMentions = true;
            }
            if (hasMentions) {
                contentBuilder.append("\n");
            }
        }

        if (project.isEmpty()) {
            contentBuilder.append("Version **").append(version).append("** has been released!");
        } else {
            contentBuilder.append("**").append(project).append("** has been updated to `").append(version).append("`!");
        }

        String profileName = context.get(DiscordPropertyKey.PROFILE_NAME);
        String profileAvatar = context.get(DiscordPropertyKey.PROFILE_AVATAR);

        int color = 5814783;
        String colorStr = context.get(DiscordPropertyKey.COLOR);
        if (colorStr != null) {
            try {
                if (colorStr.startsWith("#")) {
                    color = Integer.parseInt(colorStr.substring(1), 16);
                } else {
                    color = Integer.parseInt(colorStr);
                }
            } catch (NumberFormatException e) {
                logger.warn("Invalid color format: {}", colorStr);
            }
        }

        List<Field> fields = null;
        String linksJson = context.get(DiscordPropertyKey.LINKS);
        if (linksJson != null) {
            try {
                JsonObject linksObj = JsonParser.parseString(linksJson).getAsJsonObject();
                StringBuilder linksBuilder = new StringBuilder();
                for (Map.Entry<String, JsonElement> entry : linksObj.entrySet()) {
                    if (!linksBuilder.isEmpty()) linksBuilder.append("\n");
                    linksBuilder.append("[").append(entry.getKey()).append("](").append(entry.getValue().getAsString()).append(")");
                }

                if (!linksBuilder.isEmpty()) {
                    fields = List.of(new Field("Links", linksBuilder.toString()));
                }
            } catch (Exception e) {
                logger.warn("Invalid links format: {}", linksJson);
            }
        }

        Embed embed = new Embed(
                context.get(CommonPropertyKey.NAME, ""),
                formatDescription(context.get(CommonPropertyKey.DESCRIPTION, "")),
                color,
                fields,
                new Footer("Created by MCReleaser")
        );
        return new DefaultMessage(contentBuilder.toString().trim(), profileName, profileAvatar, List.of(embed));
    }

    private JsonElement replacePlaceholders(JsonElement element, SystemContext context) {
        if (element.isJsonObject()) {
            JsonObject jsonObject = element.getAsJsonObject();
            JsonObject newObject = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : jsonObject.entrySet()) {
                newObject.add(entry.getKey(), replacePlaceholders(entry.getValue(), context));
            }
            return newObject;
        } else if (element.isJsonArray()) {
            JsonArray jsonArray = element.getAsJsonArray();
            JsonArray newArray = new JsonArray();
            for (JsonElement e : jsonArray) {
                newArray.add(replacePlaceholders(e, context));
            }
            return newArray;
        } else if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isString()) {
                String value = primitive.getAsString();
                value = value
                        .replace("{project}", context.get(CommonPropertyKey.PROJECT, ""))
                        .replace("{name}", context.get(CommonPropertyKey.NAME, ""))
                        .replace("{version}", context.get(CommonPropertyKey.VERSION, ""))
                        .replace("{description}", formatDescription(context.get(CommonPropertyKey.DESCRIPTION, "")));
                return new JsonPrimitive(value);
            }
        }
        return element;
    }

    @Override
    public Map<PropertyKey<?>, Boolean> getPropertyKeys() {
        return Map.ofEntries(
                Map.entry(DiscordPropertyKey.URL, true),
                Map.entry(DiscordPropertyKey.FILE, false),
                Map.entry(DiscordPropertyKey.PROFILE_NAME, false),
                Map.entry(DiscordPropertyKey.PROFILE_AVATAR, false),
                Map.entry(DiscordPropertyKey.COLOR, false),
                Map.entry(DiscordPropertyKey.LINKS, false),
                Map.entry(DiscordPropertyKey.MENTIONS, false)
        );
    }

    @Override
    public Optional<BatchRunnable> createUploadRunnable(SystemContext context) {
        if (!getMissingPropertyKeys(context).isEmpty()) {
            return Optional.empty();
        }

        Logger logger = context.getLogger(getClass());
        BatchRunnable batchRunnable = new BatchRunnable();
        batchRunnable.getTaskPool(1).addLast(process -> {
            String webhookUrl = context.getRequired(DiscordPropertyKey.URL);
            String messageFilePath = context.get(DiscordPropertyKey.FILE);

            Object message;
            if (messageFilePath == null || messageFilePath.isEmpty()) {
                message = getDefaultMessage(context, logger);
            } else {
                Path messageFile = Paths.get(messageFilePath);
                if (!Files.exists(messageFile)) {
                    logger.error("Message file not found: {}", messageFile);
                    process.complete();
                    return;
                }
                try {
                    String rawContent = Files.readString(messageFile);
                    message = replacePlaceholders(JsonParser.parseString(rawContent), context);
                } catch (Exception e) {
                    logger.error("Failed to read or parse message file: {}", messageFile, e);
                    process.complete();
                    return;
                }
            }

            String content = gson.toJson(message);

            try (Methanol client = createClient()) {
                MutableRequest post = MutableRequest.POST(webhookUrl, HttpRequest.BodyPublishers.ofString(content))
                        .header("Content-Type", "application/json");
                HttpResponse<String> response = client.send(post, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    logger.info("Successfully sent Discord message");
                } else {
                    logger.error("Failed to send Discord message: {} - {}", response.statusCode(), response.body());
                }
            } catch (Exception e) {
                logger.error("Failed to send Discord message", e);
            }
            process.next();
        });

        return Optional.of(batchRunnable);
    }
}
