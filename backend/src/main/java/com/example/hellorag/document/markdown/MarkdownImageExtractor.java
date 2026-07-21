package com.example.hellorag.document.markdown;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class MarkdownImageExtractor {

    private static final Pattern IMAGE_PATTERN = Pattern.compile("!\\[(.*?)]\\((.*?)\\)");
    private static final Pattern HEADING_PATTERN = Pattern.compile("^(#{1,6})\\s+(.*)$");

    public List<MarkdownImageReference> extract(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return List.of();
        }

        List<MarkdownImageReference> references = new ArrayList<>();
        List<String> headingStack = new ArrayList<>();
        String[] lines = markdown.split("\\R", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            Matcher headingMatcher = HEADING_PATTERN.matcher(line.trim());
            if (headingMatcher.matches()) {
                int level = headingMatcher.group(1).length();
                while (headingStack.size() >= level) {
                    headingStack.remove(headingStack.size() - 1);
                }
                headingStack.add(headingMatcher.group(2).trim());
                continue;
            }

            Matcher imageMatcher = IMAGE_PATTERN.matcher(line.trim());
            if (!imageMatcher.matches()) {
                continue;
            }

            String headingPath = String.join(" > ", headingStack);
            String sectionTitle = headingStack.isEmpty() ? "" : headingStack.get(headingStack.size() - 1);
            String surroundingText = surroundingText(lines, i);
            references.add(new MarkdownImageReference(
                    references.size(),
                    headingPath,
                    sectionTitle,
                    line.trim(),
                    imageMatcher.group(2).trim(),
                    imageMatcher.group(1).trim(),
                    surroundingText
            ));
        }
        return references;
    }

    private String surroundingText(String[] lines, int imageLineIndex) {
        List<String> parts = new ArrayList<>();
        for (int i = imageLineIndex - 1; i >= 0 && parts.size() < 2; i--) {
            String candidate = lines[i].trim();
            if (!candidate.isBlank() && !candidate.startsWith("#")) {
                parts.add(0, candidate);
            }
        }
        for (int i = imageLineIndex + 1; i < lines.length && parts.size() < 4; i++) {
            String candidate = lines[i].trim();
            if (!candidate.isBlank() && !candidate.startsWith("#") && !candidate.startsWith("![")) {
                parts.add(candidate);
            }
        }
        return String.join("\n", parts);
    }
}
