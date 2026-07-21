package com.example.hellorag.document.image;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.image.ImageSelectionResult;
import com.example.hellorag.document.image.MarkdownImageSelector;
import com.example.hellorag.document.markdown.MarkdownImageReference;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class MarkdownImageSelectorTest {

    @Test
    void selectsMineruExtractedFiguresWithoutAltTextForOcrWhenContextMentionsImages() {
        MarkdownImageSelector selector = new MarkdownImageSelector(properties());
        List<MarkdownImageReference> references = List.of(
                new MarkdownImageReference(
                        0,
                        "操作流程",
                        "操作流程",
                        "![](images/0.png)",
                        "images/0.png",
                        "",
                        "配置完成后界面如下图。"
                ),
                new MarkdownImageReference(
                        1,
                        "结果截图",
                        "结果截图",
                        "![](images/1.png)",
                        "images/1.png",
                        "",
                        "页面会展示处理状态和错误信息。"
                )
        );

        Map<Integer, ImageSelectionResult> results = selector.select(references);

        assertThat(results.get(0).selected()).isTrue();
        assertThat(results.get(1).selected()).isTrue();
    }

    private ApplicationProperties properties() {
        return new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(180, 90, 20),
                null,
                null,
                null,
                new ApplicationProperties.ImageProcessingProperties(
                        true,
                        0.6d,
                        20,
                        5,
                        true,
                        true,
                        3,
                        "https://api.siliconflow.cn/v1",
                        "sf-key",
                        "deepseek-ai/DeepSeek-OCR",
                        "Extract visible text and summarize the image for retrieval."
                )
        );
    }
}
