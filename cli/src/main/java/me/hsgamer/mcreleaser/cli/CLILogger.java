package me.hsgamer.mcreleaser.cli;

import me.hsgamer.mcreleaser.core.property.SystemContext.Logger;
import org.tinylog.TaggedLogger;

import java.util.Arrays;

import static org.tinylog.Logger.tag;

public class CLILogger implements Logger {
    private final TaggedLogger logger;

    public CLILogger(String name) {
        int separator = Math.max(name.lastIndexOf('.'), name.lastIndexOf('$'));
        this.logger = tag(separator >= 0 ? name.substring(separator + 1) : name);
    }

    @Override
    public void info(String message, Object... args) {
        LogArgs logArgs = splitArgs(args);
        if (logArgs.throwable() != null) {
            logger.info(logArgs.throwable(), message, logArgs.args());
        } else {
            logger.info(message, logArgs.args());
        }
    }

    @Override
    public void warn(String message, Object... args) {
        LogArgs logArgs = splitArgs(args);
        if (logArgs.throwable() != null) {
            logger.warn(logArgs.throwable(), message, logArgs.args());
        } else {
            logger.warn(message, logArgs.args());
        }
    }

    @Override
    public void error(String message, Object... args) {
        LogArgs logArgs = splitArgs(args);
        if (logArgs.throwable() != null) {
            logger.error(logArgs.throwable(), message, logArgs.args());
        } else {
            logger.error(message, logArgs.args());
        }
    }

    private static LogArgs splitArgs(Object[] args) {
        if (args.length > 0 && args[args.length - 1] instanceof Throwable throwable) {
            return new LogArgs(throwable, Arrays.copyOf(args, args.length - 1));
        }
        return new LogArgs(null, args);
    }

    private record LogArgs(Throwable throwable, Object[] args) {
    }
}
