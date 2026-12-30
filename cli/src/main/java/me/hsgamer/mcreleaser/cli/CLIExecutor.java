package me.hsgamer.mcreleaser.cli;

import me.hsgamer.hscore.task.BatchRunnable;
import me.hsgamer.mcreleaser.bundle.BundlePlatform;
import me.hsgamer.mcreleaser.core.property.CommonPropertyKey;
import me.hsgamer.mcreleaser.core.property.PropertyKey;
import me.hsgamer.mcreleaser.core.property.SystemContext;
import me.hsgamer.mcreleaser.core.property.SystemContext.Logger;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class CLIExecutor {
    public static void main(String[] args) {
        CLISystemContext context = new CLISystemContext();
        Logger logger = context.getLogger(CLIExecutor.class);
        String platforms = context.get(CLIPropertyKey.PLATFORMS, "all");
        boolean runSync = context.get(CLIPropertyKey.SYNC, false);

        BundlePlatform bundlePlatform = new BundlePlatform(platforms, runSync);
        bundlePlatform.prepare(context);

        List<PropertyKey<?>> missingCommonKeys = getMissingKeys(
                context,
                List.of(CommonPropertyKey.NAME, CommonPropertyKey.VERSION, CommonPropertyKey.DESCRIPTION)
        );
        if (!missingCommonKeys.isEmpty()) {
            announceMissingKeys(context, logger, missingCommonKeys);
            return;
        }

        context.getRequired(CommonPropertyKey.FILES);

        List<PropertyKey<?>> missingPlatformKeys = bundlePlatform.getMissingPropertyKeys(context);
        if (!missingPlatformKeys.isEmpty()) {
            announceMissingKeys(context, logger, missingPlatformKeys);
        }

        Optional<BatchRunnable> optional = bundlePlatform.createUploadRunnable(context);
        if (optional.isEmpty()) {
            throw new RuntimeException("No platform found");
        }

        Thread thread = new Thread(optional.get());
        thread.start();
    }

    private static List<PropertyKey<?>> getMissingKeys(SystemContext context, List<PropertyKey<?>> keys) {
        return keys.stream()
                .filter(key -> context.get(key) == null)
                .toList();
    }

    private static void announceMissingKeys(SystemContext context, Logger logger, List<PropertyKey<?>> missingKeys) {
        if (context.get(CLIPropertyKey.ANNOUNCE_MISSING_KEY, false)) {
            String names = missingKeys.stream()
                    .map(PropertyKey::getKey)
                    .collect(Collectors.joining(", "));
            logger.error("The following keys are missing: {}", names);
        }
    }
}
