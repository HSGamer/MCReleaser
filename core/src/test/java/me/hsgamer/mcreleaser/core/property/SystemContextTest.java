package me.hsgamer.mcreleaser.core.property;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class SystemContextTest {
    @Test
    void defaultLoggerUsesTaggedJul() {
        String name = "me.hsgamer.mcreleaser.test." + System.nanoTime();
        Logger julLogger = Logger.getLogger(name);
        julLogger.setUseParentHandlers(false);
        List<LogRecord> records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        julLogger.addHandler(handler);
        try {
            SystemContext context = new SystemContext() {
                @Override
                public String getRawValue(String key) {
                    return null;
                }
            };
            SystemContext.Logger logger = context.getLogger(name);
            RuntimeException exception = new RuntimeException("boom");
            logger.info("Hello {}", "world");
            logger.warn("Warn", exception);
            logger.error("Error {} {}", 1, 2);

            assertEquals(3, records.size());
            assertEquals(Level.INFO, records.get(0).getLevel());
            assertEquals("Hello world", records.get(0).getMessage());
            assertEquals(Level.WARNING, records.get(1).getLevel());
            assertEquals("Warn", records.get(1).getMessage());
            assertSame(exception, records.get(1).getThrown());
            assertEquals(Level.SEVERE, records.get(2).getLevel());
            assertEquals("Error 1 2", records.get(2).getMessage());
        } finally {
            julLogger.removeHandler(handler);
        }
    }
}
