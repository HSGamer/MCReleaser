package me.hsgamer.mcreleaser.renderer.html;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MarkdownToHTMLConverterTest {
    @Test
    void hardBreakDoesNotLeaveNewlineAfterBr() {
        String markdown = "- **Title**\\\n  Description\n";
        String html = MarkdownToHTMLConverter.convert(markdown);
        assertEquals("<ul>\n<li><strong>Title</strong><br />Description</li>\n</ul>\n", html);
    }
}
