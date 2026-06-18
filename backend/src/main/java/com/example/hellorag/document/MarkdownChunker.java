package com.example.hellorag.document;

import java.util.ArrayList;
import java.util.List;

public class MarkdownChunker {

    private final int chunkSize;
    private final int chunkOverlap;

    public MarkdownChunker(int chunkSize, int chunkOverlap) {
        this.chunkSize = chunkSize;
        this.chunkOverlap = Math.min(chunkOverlap, chunkSize / 2);
    }

    public List<String> split(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return List.of();
        }

        List<String> chunks = new ArrayList<>();
        for (String section : splitByHeading(markdown.trim())) {
            if (section.length() <= chunkSize) {
                chunks.add(section);
            } else {
                chunks.addAll(splitBySize(section));
            }
        }
        return chunks.stream().filter(chunk -> !chunk.isBlank()).toList();
    }

    private List<String> splitByHeading(String markdown) {
        List<String> sections = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String[] lines = markdown.split("\\R");

        for (String line : lines) {
            boolean startsNewSection = line.matches("^#{1,6}\\s+.*") && !current.isEmpty();
            if (startsNewSection) {
                sections.add(current.toString().trim());
                current.setLength(0);
            }
            current.append(line).append("\n");
        }

        if (!current.isEmpty()) {
            sections.add(current.toString().trim());
        }
        return sections;
    }

    private List<String> splitBySize(String text) {
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + chunkSize);
            chunks.add(text.substring(start, end).trim());
            if (end == text.length()) {
                break;
            }
            start = Math.max(0, end - chunkOverlap);
        }
        return chunks;
    }
}
