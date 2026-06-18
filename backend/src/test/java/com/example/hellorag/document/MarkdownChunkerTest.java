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
    void usesOverlappingCharacterChunksForLongMarkdownSections() {
        MarkdownChunker chunker = new MarkdownChunker(30, 5);
        String markdown = "# Long\n\nabcdefghijklmnopqrstuvwxyz0123456789";

        List<String> chunks = chunker.split(markdown);

        assertThat(chunks).hasSizeGreaterThan(1);
        String first = chunks.get(0);
        String second = chunks.get(1);
        assertThat(second).startsWith(first.substring(first.length() - 5));
    }
}
