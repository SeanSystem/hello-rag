package com.example.hellorag.document.chunking;

import com.example.hellorag.document.chunking.ChunkingResult;
import com.example.hellorag.document.chunking.MarkdownChunker;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class MarkdownChunkerTest {

    @Test
    void groupsSmallHeadingSectionsIntoSingleParentAndChildChunk() {
        MarkdownChunker chunker = new MarkdownChunker(260, 220, 10);
        String markdown = """
                # Product Manual

                Intro paragraph.

                ## Install

                Download the package and run the installer.

                ## Usage

                Start the app and upload a document.
                """;

        ChunkingResult result = chunker.split(markdown);

        assertThat(result.parents()).hasSize(1);
        assertThat(result.children()).hasSize(1);
        assertThat(result.parents().get(0).content())
                .contains("# Product Manual")
                .contains("## Install")
                .contains("## Usage");
        assertThat(result.children().get(0).content())
                .contains("# Product Manual")
                .contains("## Install")
                .contains("## Usage");
    }

    @Test
    void doesNotLeaveTinyNumericHeadingsAsStandaloneParents() {
        MarkdownChunker chunker = new MarkdownChunker(320, 260, 10);
        String markdown = """
                # 01

                # 背景与挑战

                AI 输出难以稳定复用，需要把测试上下文、业务知识与执行工具串起来。

                # 人机分工模糊不清

                团队未清晰界定 AI 与人工的职责边界，容易把复杂决策和重复操作放错位置。
                """;

        ChunkingResult result = chunker.split(markdown);

        assertThat(result.parents()).hasSize(1);
        assertThat(result.children()).hasSize(1);
        assertThat(result.parents().get(0).content())
                .contains("# 01")
                .contains("# 背景与挑战")
                .contains("# 人机分工模糊不清");
    }

    @Test
    void splitsMarkdownIntoParentAndChildChunks() {
        MarkdownChunker chunker = new MarkdownChunker(220, 80, 20);
        String markdown = """
                # Guide

                ## Install

                Step one is long enough to need its own child chunk. Step one still belongs to install.

                Step two is also long enough to require a separate child chunk while sharing the same parent section.

                ## Usage

                Ask a question and inspect the answer sources.
                """;

        ChunkingResult result = chunker.split(markdown);

        assertThat(result.parents()).hasSize(2);
        assertThat(result.children()).hasSize(3);
        assertThat(result.children().get(0).parentIndex()).isEqualTo(0);
        assertThat(result.children().get(1).parentIndex()).isEqualTo(0);
        assertThat(result.children().get(2).parentIndex()).isEqualTo(1);
        assertThat(result.parents().get(0).headingPath()).isEqualTo("Guide > Install");
        assertThat(result.parents().get(1).headingPath()).isEqualTo("Guide > Usage");
    }

    @Test
    void keepsLargeTableChildrenUnderSingleParent() {
        MarkdownChunker chunker = new MarkdownChunker(320, 120, 10);
        String markdown = """
                # Prices

                ## 2026

                | Name | Price | Note |
                | --- | --- | --- |
                | A | 10 | alpha alpha alpha |
                | B | 20 | beta beta beta |
                | C | 30 | gamma gamma gamma |
                | D | 40 | delta delta delta |
                | E | 50 | epsilon epsilon epsilon |
                """;

        ChunkingResult result = chunker.split(markdown);

        assertThat(result.parents()).hasSize(1);
        assertThat(result.children()).hasSizeGreaterThan(1);
        assertThat(result.children())
                .allSatisfy(child -> {
                    assertThat(child.parentIndex()).isEqualTo(0);
                    assertThat(child.headingPath()).isEqualTo("Prices > 2026");
                    assertThat(child.content())
                            .contains("| Name | Price | Note |")
                            .contains("| --- | --- | --- |");
                });
        assertThat(result.children().get(0).content()).contains("| A | 10");
        assertThat(result.children().get(result.children().size() - 1).content()).contains("| E | 50");
    }

    @Test
    void keepsFencedCodeBlocksTogetherInsideChildChunk() {
        MarkdownChunker chunker = new MarkdownChunker(240, 80, 10);
        String markdown = """
                # Example

                ## Java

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

        ChunkingResult result = chunker.split(markdown);

        assertThat(result.children()).anySatisfy(child -> assertThat(child.content())
                .contains("```java")
                .contains("System.out.println")
                .contains("```"));
        assertThat(result.children().stream().filter(child -> child.content().contains("```java"))).hasSize(1);
    }
}
