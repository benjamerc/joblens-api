package com.joblens.offer.infrastructure.getonboard;

import lombok.experimental.UtilityClass;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@UtilityClass
class HtmlCleaner {

    private final Set<String> LINE_ENDING_TAGS = Set.of("p", "li", "h1", "h2", "h3", "h4", "h5", "h6");

    String clean(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        NodeTraversor.traverse(new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof TextNode textNode) {
                    text.append(textNode.text());
                } else if (node instanceof Element element && element.nameIs("br")) {
                    text.append('\n');
                } else if (node instanceof Element element && element.nameIs("li")) {
                    if (!isAtLineStart(text)) {
                        text.append('\n');
                    }
                    text.append("- ");
                }
            }

            @Override
            public void tail(Node node, int depth) {
                if (node instanceof Element element && LINE_ENDING_TAGS.contains(element.normalName())) {
                    text.append('\n');
                } else if (node instanceof Element element && element.nameIs("div") && !isAtLineStart(text)) {
                    // Only when the line has text, so nested divs do not add blank lines.
                    text.append('\n');
                }
            }
        }, Jsoup.parseBodyFragment(html).body());
        return normalizeWhitespace(text.toString());
    }

    private boolean isAtLineStart(StringBuilder text) {
        return text.substring(text.lastIndexOf("\n") + 1).isBlank();
    }

    private String normalizeWhitespace(String text) {
        // \h also matches the no-break space that &nbsp; decodes to.
        String strippedLines = Arrays.stream(text.replaceAll("\\h+", " ").split("\n"))
                .map(String::strip)
                .collect(Collectors.joining("\n"));
        return strippedLines.replaceAll("\n{3,}", "\n\n").strip();
    }
}
