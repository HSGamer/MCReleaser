package me.hsgamer.mcreleaser.core.property;

import java.util.Arrays;
import java.util.logging.Level;
import java.util.logging.Logger;

final class JulLogger implements SystemContext.Logger {
    private final Logger logger;

    JulLogger(String name) {
        this.logger = Logger.getLogger(name);
    }

    @Override
    public void info(String message, Object... args) {
        log(Level.INFO, message, args);
    }

    @Override
    public void warn(String message, Object... args) {
        log(Level.WARNING, message, args);
    }

    @Override
    public void error(String message, Object... args) {
        log(Level.SEVERE, message, args);
    }

    private void log(Level level, String message, Object... args) {
        Throwable throwable = null;
        if (args.length > 0 && args[args.length - 1] instanceof Throwable t) {
            throwable = t;
            args = Arrays.copyOf(args, args.length - 1);
        }
        String formatted = format(message, args);
        if (throwable != null) {
            logger.log(level, formatted, throwable);
        } else {
            logger.log(level, formatted);
        }
    }

    private static String format(String message, Object... args) {
        int argIndex = 0;
        StringBuilder builder = new StringBuilder();
        int i = 0;
        while (i < message.length()) {
            int placeholder = message.indexOf("{}", i);
            if (placeholder < 0 || argIndex >= args.length) {
                builder.append(message, i, message.length());
                break;
            }
            builder.append(message, i, placeholder);
            builder.append(args[argIndex++]);
            i = placeholder + 2;
        }
        return builder.toString();
    }
}
