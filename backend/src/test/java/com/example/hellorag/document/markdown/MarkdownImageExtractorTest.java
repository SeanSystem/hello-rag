package com.example.hellorag.document.markdown;

import com.example.hellorag.document.markdown.MarkdownImageExtractor;
import com.example.hellorag.document.markdown.MarkdownImageReference;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class MarkdownImageExtractorTest {

    @Test
    void extractsImageReferencesWithSectionContext() {
        MarkdownImageExtractor extractor = new MarkdownImageExtractor();

        List<MarkdownImageReference> references = extractor.extract("""
                # Overview

                系统总体架构如下图所示。

                ![架构图](images/architecture.jpg)

                ## Logs

                控制台报错截图如下。

                ![](images/error.png)
                """);

        assertThat(references).hasSize(2);
        assertThat(references.get(0).headingPath()).isEqualTo("Overview");
        assertThat(references.get(0).altText()).isEqualTo("架构图");
        assertThat(references.get(0).imagePath()).isEqualTo("images/architecture.jpg");
        assertThat(references.get(0).surroundingText()).contains("系统总体架构如下图所示");
        assertThat(references.get(1).headingPath()).isEqualTo("Overview > Logs");
        assertThat(references.get(1).surroundingText()).contains("控制台报错截图如下");
    }
}
