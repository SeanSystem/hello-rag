package com.example.hellorag.document.markdown;


public record MarkdownImageReference(
        int imageIndex,
        String headingPath,
        String sectionTitle,
        String markdownImageText,
        String imagePath,
        String altText,
        String surroundingText
) {
}
