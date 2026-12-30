package me.hsgamer.mcreleaser.discord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DiscordPlatformTest {
    @Test
    void stripsHardBreakBackslash() {
        String description = "- **Title**\\\n  Description\n- **Other**\\\r\n  More";
        assertEquals("- **Title**\n  Description\n- **Other**\n  More", DiscordPlatform.formatDescription(description));
    }

    @Test
    void keepsEscapedBackslash() {
        assertEquals("a \\\\ b", DiscordPlatform.formatDescription("a \\\\ b"));
    }
}
