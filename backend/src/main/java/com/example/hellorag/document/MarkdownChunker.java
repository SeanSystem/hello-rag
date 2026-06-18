package com.example.hellorag.document;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class MarkdownChunker {

    private static final Pattern HEADING_PATTERN = Pattern.compile("^#{1,6}\\s+.*");
    private static final Pattern TABLE_ROW_PATTERN = Pattern.compile("^\\s*\\|.*\\|\\s*$");
    private static final Pattern TABLE_SEPARATOR_PATTERN = Pattern.compile(
            "^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$"
    );
    private static final Pattern FENCE_PATTERN = Pattern.compile("^\\s*(```|~~~).*");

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
                chunks.addAll(splitSection(section));
            }
        }
        return chunks.stream().filter(chunk -> !chunk.isBlank()).toList();
    }

    private List<String> splitSection(String section) {
        List<MarkdownBlock> blocks = splitByBlocks(section);
        if (blocks.isEmpty()) {
            return List.of();
        }

        String context = "";
        if (blocks.get(0).type() == BlockType.HEADING) {
            context = blocks.remove(0).content();
        }

        List<String> chunks = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (MarkdownBlock block : blocks) {
            if (block.type() == BlockType.TABLE && withContext(context, block.content()).length() > chunkSize) {
                flush(chunks, context, current);
                chunks.addAll(splitTable(context, block.content()));
                continue;
            }

            if (block.type() == BlockType.CODE) {
                String candidate = candidate(context, current, block.content());
                if (!current.isEmpty() && candidate.length() > chunkSize) {
                    flush(chunks, context, current);
                }
                chunks.add(withContext(context, block.content()));
                continue;
            }

            if (withContext(context, block.content()).length() > chunkSize) {
                flush(chunks, context, current);
                chunks.addAll(splitLongTextBlock(context, block.content()));
                continue;
            }

            String candidate = candidate(context, current, block.content());
            if (!current.isEmpty() && candidate.length() > chunkSize) {
                flush(chunks, context, current);
            }
            current.add(block.content());
        }
        flush(chunks, context, current);
        return chunks;
    }

    private List<String> splitByHeading(String markdown) {
        List<String> sections = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String[] lines = markdown.split("\\R");

        for (String line : lines) {
            boolean startsNewSection = isHeading(line) && !current.isEmpty();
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

    private List<MarkdownBlock> splitByBlocks(String markdown) {
        List<MarkdownBlock> blocks = new ArrayList<>();
        String[] lines = markdown.split("\\R", -1);
        int index = 0;
        while (index < lines.length) {
            String line = lines[index];
            if (line.isBlank()) {
                index++;
                continue;
            }

            if (isHeading(line)) {
                blocks.add(new MarkdownBlock(BlockType.HEADING, line.trim()));
                index++;
                continue;
            }

            if (isFence(line)) {
                BlockRead read = readCodeBlock(lines, index);
                blocks.add(new MarkdownBlock(BlockType.CODE, read.content()));
                index = read.nextIndex();
                continue;
            }

            if (isTableStart(lines, index)) {
                BlockRead read = readTable(lines, index);
                blocks.add(new MarkdownBlock(BlockType.TABLE, read.content()));
                index = read.nextIndex();
                continue;
            }

            BlockRead read = readTextBlock(lines, index);
            blocks.add(new MarkdownBlock(BlockType.TEXT, read.content()));
            index = read.nextIndex();
        }
        return blocks;
    }

    private BlockRead readCodeBlock(String[] lines, int start) {
        String fence = lines[start].trim().startsWith("~~~") ? "~~~" : "```";
        StringBuilder block = new StringBuilder();
        int index = start;
        while (index < lines.length) {
            block.append(lines[index]).append("\n");
            if (index > start && lines[index].trim().startsWith(fence)) {
                index++;
                break;
            }
            index++;
        }
        return new BlockRead(block.toString().trim(), index);
    }

    private BlockRead readTable(String[] lines, int start) {
        StringBuilder block = new StringBuilder();
        int index = start;
        while (index < lines.length && isTableRow(lines[index])) {
            block.append(lines[index]).append("\n");
            index++;
        }
        return new BlockRead(block.toString().trim(), index);
    }

    private BlockRead readTextBlock(String[] lines, int start) {
        StringBuilder block = new StringBuilder();
        int index = start;
        while (index < lines.length
                && !lines[index].isBlank()
                && !isHeading(lines[index])
                && !isFence(lines[index])
                && !isTableStart(lines, index)) {
            block.append(lines[index]).append("\n");
            index++;
        }
        return new BlockRead(block.toString().trim(), index);
    }

    private List<String> splitTable(String context, String table) {
        String[] lines = table.split("\\R");
        if (lines.length <= 2) {
            return List.of(withContext(context, table));
        }

        String header = lines[0];
        String separator = lines[1];
        List<String> chunks = new ArrayList<>();
        List<String> rows = new ArrayList<>();
        for (int i = 2; i < lines.length; i++) {
            rows.add(lines[i]);
        }

        List<String> currentRows = new ArrayList<>();
        for (String row : rows) {
            currentRows.add(row);
            String candidate = tableChunk(context, header, separator, currentRows);
            if (candidate.length() > chunkSize && currentRows.size() > 1) {
                String overflowingRow = currentRows.remove(currentRows.size() - 1);
                chunks.add(tableChunk(context, header, separator, currentRows));
                currentRows = overlapRows(currentRows);
                currentRows.add(overflowingRow);
            }
        }

        if (!currentRows.isEmpty()) {
            chunks.add(tableChunk(context, header, separator, currentRows));
        }
        return chunks;
    }

    private List<String> overlapRows(List<String> rows) {
        if (rows.isEmpty() || chunkOverlap == 0) {
            return new ArrayList<>();
        }
        int rowOverlap = Math.min(2, rows.size());
        return new ArrayList<>(rows.subList(rows.size() - rowOverlap, rows.size()));
    }

    private String tableChunk(String context, String header, String separator, List<String> rows) {
        StringBuilder chunk = new StringBuilder();
        chunk.append(header).append("\n").append(separator);
        for (String row : rows) {
            chunk.append("\n").append(row);
        }
        return withContext(context, chunk.toString());
    }

    private List<String> splitLongTextBlock(String context, String text) {
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String sentence : text.split("(?<=[。！？.!?])\\s+")) {
            if (sentence.isBlank()) {
                continue;
            }
            String candidate = current.isEmpty() ? sentence : current + " " + sentence;
            if (!current.isEmpty() && withContext(context, candidate).length() > chunkSize) {
                chunks.add(withContext(context, current.toString()));
                current.setLength(0);
            }
            if (withContext(context, sentence).length() > chunkSize) {
                flushLongTextFallback(chunks, context, sentence);
            } else {
                if (!current.isEmpty()) {
                    current.append(" ");
                }
                current.append(sentence);
            }
        }
        if (!current.isEmpty()) {
            chunks.add(withContext(context, current.toString()));
        }
        return chunks;
    }

    private void flushLongTextFallback(List<String> chunks, String context, String text) {
        int contextLength = context.isBlank() ? 0 : context.length() + 2;
        int payloadSize = Math.max(80, chunkSize - contextLength);
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + payloadSize);
            if (end < text.length()) {
                int whitespace = text.lastIndexOf(' ', end);
                if (whitespace > start + payloadSize / 2) {
                    end = whitespace;
                }
            }
            chunks.add(withContext(context, text.substring(start, end).trim()));
            if (end == text.length()) {
                break;
            }
            start = Math.max(0, end - chunkOverlap);
        }
    }

    private void flush(List<String> chunks, String context, List<String> current) {
        if (current.isEmpty()) {
            return;
        }
        chunks.add(withContext(context, String.join("\n\n", current)));
        current.clear();
    }

    private String candidate(String context, List<String> current, String nextBlock) {
        if (current.isEmpty()) {
            return withContext(context, nextBlock);
        }
        return withContext(context, String.join("\n\n", current) + "\n\n" + nextBlock);
    }

    private String withContext(String context, String content) {
        if (context.isBlank()) {
            return content.trim();
        }
        if (content.isBlank()) {
            return context.trim();
        }
        return context.trim() + "\n\n" + content.trim();
    }

    private boolean isHeading(String line) {
        return HEADING_PATTERN.matcher(line).matches();
    }

    private boolean isFence(String line) {
        return FENCE_PATTERN.matcher(line).matches();
    }

    private boolean isTableStart(String[] lines, int index) {
        return index + 1 < lines.length
                && isTableRow(lines[index])
                && TABLE_SEPARATOR_PATTERN.matcher(lines[index + 1]).matches();
    }

    private boolean isTableRow(String line) {
        return TABLE_ROW_PATTERN.matcher(line).matches();
    }

    private enum BlockType {
        HEADING,
        TEXT,
        TABLE,
        CODE
    }

    private record MarkdownBlock(BlockType type, String content) {
    }

    private record BlockRead(String content, int nextIndex) {
    }
}
