package me.hsgamer.mcreleaser.renderer.html;

import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.NodeRenderer;
import org.commonmark.renderer.html.HtmlRenderer;

import java.util.Set;

public class MarkdownToHTMLConverter {
    private static final Parser parser = Parser.builder().build();
    private static final HtmlRenderer renderer = HtmlRenderer.builder()
            .nodeRendererFactory(context -> new NodeRenderer() {
                @Override
                public Set<Class<? extends Node>> getNodeTypes() {
                    return Set.of(HardLineBreak.class);
                }

                @Override
                public void render(Node node) {
                    // No trailing newline: sites that also treat HTML newlines as breaks would show an empty line
                    context.getWriter().raw("<br />");
                }
            })
            .build();

    public static String convert(String markdown) {
        Node document = parser.parse(markdown);
        return renderer.render(document);
    }
}
