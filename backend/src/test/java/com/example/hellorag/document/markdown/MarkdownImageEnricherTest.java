package com.example.hellorag.document.markdown;

import com.example.hellorag.document.image.ImageSelectionResult;
import com.example.hellorag.document.image.ImageUnderstandingResult;
import com.example.hellorag.document.markdown.MarkdownEnrichmentResult;
import com.example.hellorag.document.markdown.MarkdownImageEnricher;
import com.example.hellorag.document.markdown.MarkdownImageReference;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class MarkdownImageEnricherTest {

    @Test
    void removesLowValueImagesAndReplacesUsefulOnesWithInsightBlocks() {
        MarkdownImageEnricher enricher = new MarkdownImageEnricher();
        String markdown = """
                # Overview

                系统总体架构如下图所示。

                ![架构图](images/architecture.jpg)

                ![](images/logo.png)
                """;
        List<MarkdownImageReference> references = List.of(
                new MarkdownImageReference(
                        0,
                        "Overview",
                        "Overview",
                        "![架构图](images/architecture.jpg)",
                        "images/architecture.jpg",
                        "架构图",
                        "系统总体架构如下图所示。"
                ),
                new MarkdownImageReference(
                        1,
                        "Overview",
                        "Overview",
                        "![](images/logo.png)",
                        "images/logo.png",
                        "",
                        ""
                )
        );
        Map<Integer, ImageSelectionResult> selections = Map.of(
                0, new ImageSelectionResult(0, true, 0.92d, "heading and nearby text indicate architecture diagram"),
                1, new ImageSelectionResult(1, false, 0.05d, "decorative asset")
        );
        Map<Integer, ImageUnderstandingResult> understanding = Map.of(
                0, new ImageUnderstandingResult("architecture-diagram", "Upload / MinerU / Milvus", "该图描述了文档处理与检索链路。", 0.88d, "siliconflow")
        );

        MarkdownEnrichmentResult result = enricher.enrich(markdown, references, selections, understanding);

        assertThat(result.cleanedMarkdown()).contains("[Image Insight]");
        assertThat(result.cleanedMarkdown()).contains("Type: architecture-diagram");
        assertThat(result.cleanedMarkdown()).contains("Summary: 该图描述了文档处理与检索链路。");
        assertThat(result.cleanedMarkdown()).doesNotContain("![](images/logo.png)");
        assertThat(result.selectedImages()).hasSize(1);
        assertThat(result.filteredOutImages()).hasSize(1);
    }
}
