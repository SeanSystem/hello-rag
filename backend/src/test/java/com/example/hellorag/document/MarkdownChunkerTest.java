package com.example.hellorag.document;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownChunkerTest {

    @Test
    void splitsMarkdownByHeadingsBeforeUsingSizeFallback() {
        MarkdownChunker chunker = new MarkdownChunker(80, 10);
        String markdown = """
                # Product Manual

                Intro paragraph.

                ## Install

                Download the package and run the installer.

                ## Usage

                Start the app and upload a document.
                """;

        List<String> chunks = chunker.split(markdown);

        assertThat(chunks).hasSize(3);
        assertThat(chunks.get(0)).contains("# Product Manual").contains("Intro paragraph");
        assertThat(chunks.get(1)).startsWith("## Install");
        assertThat(chunks.get(2)).startsWith("## Usage");
    }

    @Test
    void keepsParagraphBoundariesWhenSectionExceedsChunkSize() {
        MarkdownChunker chunker = new MarkdownChunker(70, 10);
        String markdown = """
                # Long

                First paragraph has enough text to stand alone in one semantic chunk.

                Second paragraph should start a new chunk instead of being cut mid sentence.
                """;

        List<String> chunks = chunker.split(markdown);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0))
                .contains("# Long")
                .contains("First paragraph")
                .doesNotContain("Second paragraph");
        assertThat(chunks.get(1))
                .contains("# Long")
                .contains("Second paragraph");
    }

    @Test
    void splitsLargeTablesByRowsAndRepeatsTableHeader() {
        MarkdownChunker chunker = new MarkdownChunker(120, 10);
        String markdown = """
                # Prices

                | Name | Price | Note |
                | --- | --- | --- |
                | A | 10 | alpha alpha alpha |
                | B | 20 | beta beta beta |
                | C | 30 | gamma gamma gamma |
                | D | 40 | delta delta delta |
                | E | 50 | epsilon epsilon epsilon |
                """;

        List<String> chunks = chunker.split(markdown);

        assertThat(chunks).hasSizeGreaterThan(1);
        assertThat(chunks)
                .allSatisfy(chunk -> assertThat(chunk)
                        .contains("# Prices")
                        .contains("| Name | Price | Note |")
                        .contains("| --- | --- | --- |"));
        assertThat(chunks.get(0)).contains("| A | 10").doesNotContain("| E | 50");
        assertThat(chunks.get(chunks.size() - 1)).contains("| E | 50");
    }

    @Test
    void keepsFencedCodeBlocksTogether() {
        MarkdownChunker chunker = new MarkdownChunker(80, 10);
        String markdown = """
                # Example

                Before code.

                ```java
                class Demo {
                    void run() {
                        System.out.println("hello world");
                    }
                }
                ```

                After code.
                """;

        List<String> chunks = chunker.split(markdown);

        assertThat(chunks).anySatisfy(chunk -> assertThat(chunk)
                .contains("```java")
                .contains("System.out.println")
                .contains("```"));
        assertThat(chunks.stream().filter(chunk -> chunk.contains("```java"))).hasSize(1);
    }
}
