package com.example.hellorag.document.chunking;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class MarkdownChunker {

    private static final Pattern HEADING_PATTERN = Pattern.compile("^(#{1,6})\\s+.*");
    private static final Pattern TABLE_ROW_PATTERN = Pattern.compile("^\\s*\\|.*\\|\\s*$");
    private static final Pattern TABLE_SEPARATOR_PATTERN = Pattern.compile(
            "^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$"
    );
    private static final Pattern FENCE_PATTERN = Pattern.compile("^\\s*(```|~~~).*");

    private final int parentChunkSize;
    private final int childChunkSize;
    private final int childChunkOverlap;

    public MarkdownChunker(int parentChunkSize, int childChunkSize, int childChunkOverlap) {
        this.parentChunkSize = parentChunkSize;
        this.childChunkSize = childChunkSize;
        this.childChunkOverlap = Math.min(childChunkOverlap, childChunkSize / 2);
    }

    public ChunkingResult split(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return new ChunkingResult(List.of(), List.of());
        }

        List<Section> sections = normalizeSections(parseSections(markdown.trim()));
        if (sections.isEmpty()) {
            return new ChunkingResult(List.of(), List.of());
        }

        List<ParentGroup> groups = buildParentGroups(sections);
        List<ParentChunkDraft> parents = new ArrayList<>(groups.size());
        List<ChildChunkDraft> children = new ArrayList<>();
        int childChunkIndex = 0;

        for (int parentIndex = 0; parentIndex < groups.size(); parentIndex++) {
            ParentGroup group = groups.get(parentIndex);
            ParentChunkDraft parent = new ParentChunkDraft(
                    parentIndex,
                    group.headingPath(),
                    group.title(),
                    renderSections(group.sections())
            );
            parents.add(parent);

            List<String> parentChildren = splitChildren(group.sections());
            for (int childIndex = 0; childIndex < parentChildren.size(); childIndex++) {
                children.add(new ChildChunkDraft(
                        childChunkIndex++,
                        parentIndex,
                        childIndex,
                        group.headingPath(),
                        group.title(),
                        parentChildren.get(childIndex),
                        null,
                        null
                ));
            }
        }

        return new ChunkingResult(parents, children);
    }

    private List<Section> parseSections(String markdown) {
        List<Section> sections = new ArrayList<>();
        List<Heading> headingStack = new ArrayList<>();
        String currentHeading = null;
        List<String> currentContext = List.of();
        String currentPath = "";
        String currentTitle = "";
        StringBuilder currentBody = new StringBuilder();

        for (String line : markdown.split("\\R", -1)) {
            if (isHeading(line)) {
                flushSection(sections, currentContext, currentHeading, currentPath, currentTitle, currentBody);
                int level = headingLevel(line);
                while (headingStack.size() >= level) {
                    headingStack.remove(headingStack.size() - 1);
                }
                String title = headingTitle(line);
                headingStack.add(new Heading(level, line.trim(), title));
                currentContext = headingStack.stream()
                        .limit(Math.max(0, headingStack.size() - 1L))
                        .map(Heading::line)
                        .toList();
                currentHeading = line.trim();
                currentPath = headingStack.stream().map(Heading::title).reduce((left, right) -> left + " > " + right).orElse("");
                currentTitle = title;
                continue;
            }

            if (currentHeading == null) {
                continue;
            }
            currentBody.append(line).append("\n");
        }

        flushSection(sections, currentContext, currentHeading, currentPath, currentTitle, currentBody);
        return sections;
    }

    private void flushSection(
            List<Section> sections,
            List<String> contextLines,
            String headingLine,
            String headingPath,
            String title,
            StringBuilder bodyBuilder
    ) {
        if (headingLine == null) {
            bodyBuilder.setLength(0);
            return;
        }
        String body = bodyBuilder.toString().trim();
        sections.add(new Section(contextLines, headingLine, headingPath, title, body));
        bodyBuilder.setLength(0);
    }

    private List<Section> normalizeSections(List<Section> sections) {
        List<Section> normalized = new ArrayList<>();
        for (int i = 0; i < sections.size(); i++) {
            Section section = sections.get(i);
            Section next = i + 1 < sections.size() ? sections.get(i + 1) : null;
            if (section.body().isBlank()
                    && next != null
                    && next.contextLines().contains(section.headingLine())) {
                continue;
            }
            normalized.add(section);
        }
        return normalized;
    }

    private List<ParentGroup> buildParentGroups(List<Section> sections) {
        List<ParentGroup> groups = new ArrayList<>();
        List<Section> current = new ArrayList<>();
        for (Section section : sections) {
            if (!current.isEmpty() && renderSections(append(current, section)).length() > parentChunkSize) {
                groups.add(toParentGroup(current));
                current = new ArrayList<>();
            }
            current.add(section);
        }
        if (!current.isEmpty()) {
            groups.add(toParentGroup(current));
        }
        return groups;
    }

    private ParentGroup toParentGroup(List<Section> sections) {
        String headingPath = commonHeadingPath(sections);
        String title = headingPath.contains(" > ")
                ? headingPath.substring(headingPath.lastIndexOf(" > ") + 3)
                : headingPath;
        if (title.isBlank()) {
            title = headingTitle(sections.get(0).headingLine());
        }
        return new ParentGroup(List.copyOf(sections), headingPath, title);
    }

    private String commonHeadingPath(List<Section> sections) {
        List<String> prefix = null;
        for (Section section : sections) {
            List<String> segments = splitPath(section.headingPath());
            if (prefix == null) {
                prefix = new ArrayList<>(segments);
                continue;
            }
            int limit = Math.min(prefix.size(), segments.size());
            int match = 0;
            while (match < limit && prefix.get(match).equals(segments.get(match))) {
                match++;
            }
            prefix = new ArrayList<>(prefix.subList(0, match));
        }
        if (prefix == null || prefix.isEmpty()) {
            return sections.get(0).headingPath();
        }
        return String.join(" > ", prefix);
    }

    private List<String> splitPath(String headingPath) {
        if (headingPath == null || headingPath.isBlank()) {
            return List.of();
        }
        return List.of(headingPath.split("\\s>\\s"));
    }

    private List<String> splitChildren(List<Section> sections) {
        List<String> chunks = new ArrayList<>();
        List<Section> current = new ArrayList<>();
        for (Section section : sections) {
            String sectionContent = renderSection(section);
            if (sectionContent.length() <= childChunkSize) {
                if (!current.isEmpty() && renderSections(append(current, section)).length() > childChunkSize) {
                    chunks.add(renderSections(current));
                    current = new ArrayList<>();
                }
                current.add(section);
                continue;
            }

            if (!current.isEmpty()) {
                chunks.add(renderSections(current));
                current = new ArrayList<>();
            }
            chunks.addAll(splitLargeSection(section));
        }

        if (!current.isEmpty()) {
            chunks.add(renderSections(current));
        }

        return chunks.stream().filter(chunk -> !chunk.isBlank()).toList();
    }

    private List<Section> append(List<Section> sections, Section next) {
        List<Section> appended = new ArrayList<>(sections);
        appended.add(next);
        return appended;
    }

    private List<String> splitLargeSection(Section section) {
        List<MarkdownBlock> blocks = splitByBlocks(section.body());
        if (blocks.isEmpty()) {
            return List.of(renderSection(section));
        }

        String context = renderHeadingChain(section);
        List<String> chunks = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (MarkdownBlock block : blocks) {
            if (block.type() == BlockType.TABLE && withContext(context, block.content()).length() > childChunkSize) {
                flush(chunks, context, current);
                chunks.addAll(splitTable(context, block.content()));
                continue;
            }

            if (block.type() == BlockType.CODE) {
                String candidate = candidate(context, current, block.content());
                if (!current.isEmpty() && candidate.length() > childChunkSize) {
                    flush(chunks, context, current);
                }
                chunks.add(withContext(context, block.content()));
                continue;
            }

            if (withContext(context, block.content()).length() > childChunkSize) {
                flush(chunks, context, current);
                if (withContext(context, block.content()).length() <= childChunkSize + Math.max(60, childChunkOverlap * 3)) {
                    chunks.add(withContext(context, block.content()));
                    continue;
                }
                chunks.addAll(splitLongTextBlock(context, block.content()));
                continue;
            }

            String candidate = candidate(context, current, block.content());
            if (!current.isEmpty() && candidate.length() > childChunkSize) {
                flush(chunks, context, current);
            }
            current.add(block.content());
        }
        flush(chunks, context, current);
        return chunks;
    }

    private String renderSections(List<Section> sections) {
        StringBuilder builder = new StringBuilder();
        List<String> previousChain = List.of();
        for (Section section : sections) {
            List<String> common = commonPrefix(previousChain, section.contextLines());
            appendBlock(builder, renderSection(section, common.size()));
            previousChain = section.fullHeadingChain();
        }
        return builder.toString().trim();
    }

    private List<String> commonPrefix(List<String> left, List<String> right) {
        int limit = Math.min(left.size(), right.size());
        int match = 0;
        while (match < limit && left.get(match).equals(right.get(match))) {
            match++;
        }
        return right.subList(0, match);
    }

    private String renderSection(Section section) {
        return renderSection(section, 0);
    }

    private String renderSection(Section section, int contextSkip) {
        StringBuilder builder = new StringBuilder();
        for (int i = contextSkip; i < section.contextLines().size(); i++) {
            appendBlock(builder, section.contextLines().get(i));
        }
        appendBlock(builder, section.headingLine());
        if (!section.body().isBlank()) {
            appendBlock(builder, section.body());
        }
        return builder.toString().trim();
    }

    private String renderHeadingChain(Section section) {
        StringBuilder builder = new StringBuilder();
        for (String contextLine : section.contextLines()) {
            appendBlock(builder, contextLine);
        }
        appendBlock(builder, section.headingLine());
        return builder.toString().trim();
    }

    private void appendBlock(StringBuilder builder, String block) {
        if (block == null || block.isBlank()) {
            return;
        }
        if (!builder.isEmpty()) {
            builder.append("\n\n");
        }
        builder.append(block.trim());
    }

    private List<MarkdownBlock> splitByBlocks(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return List.of();
        }
        List<MarkdownBlock> blocks = new ArrayList<>();
        String[] lines = markdown.split("\\R", -1);
        int index = 0;
        while (index < lines.length) {
            String line = lines[index];
            if (line.isBlank()) {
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
        List<String> rows = new ArrayList<>();
        for (int i = 2; i < lines.length; i++) {
            rows.add(lines[i]);
        }

        List<String> chunks = new ArrayList<>();
        List<String> currentRows = new ArrayList<>();
        for (String row : rows) {
            currentRows.add(row);
            String candidate = tableChunk(context, header, separator, currentRows);
            if (candidate.length() > childChunkSize && currentRows.size() > 1) {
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
        if (rows.isEmpty() || childChunkOverlap == 0) {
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
            if (!current.isEmpty() && withContext(context, candidate).length() > childChunkSize) {
                chunks.add(withContext(context, current.toString()));
                current.setLength(0);
            }
            if (withContext(context, sentence).length() > childChunkSize) {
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
        int payloadSize = Math.max(80, childChunkSize - contextLength);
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
            start = Math.max(0, end - childChunkOverlap);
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

    private int headingLevel(String line) {
        int level = 0;
        while (level < line.length() && line.charAt(level) == '#') {
            level++;
        }
        return level;
    }

    private String headingTitle(String line) {
        return line.replaceFirst("^#{1,6}\\s+", "").trim();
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
        TEXT,
        TABLE,
        CODE
    }

    private record Heading(int level, String line, String title) {
    }

    private record Section(
            List<String> contextLines,
            String headingLine,
            String headingPath,
            String title,
            String body
    ) {
        private List<String> fullHeadingChain() {
            List<String> chain = new ArrayList<>(contextLines);
            chain.add(headingLine);
            return chain;
        }
    }

    private record ParentGroup(List<Section> sections, String headingPath, String title) {
    }

    private record MarkdownBlock(BlockType type, String content) {
    }

    private record BlockRead(String content, int nextIndex) {
    }
}
