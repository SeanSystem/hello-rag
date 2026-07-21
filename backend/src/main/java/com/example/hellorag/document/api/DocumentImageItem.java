package com.example.hellorag.document.api;

import com.example.hellorag.document.domain.StoredDocumentImage;

public record DocumentImageItem(
        String id,
        int imageIndex,
        String sectionHeadingPath,
        String sectionTitle,
        String markdownImageText,
        String imagePath,
        String altText,
        String surroundingText,
        double candidateScore,
        boolean selected,
        String imageType,
        String ocrText,
        String imageSummary,
        String importanceReason,
        String processingStatus
) {
    public static DocumentImageItem from(StoredDocumentImage image) {
        return new DocumentImageItem(
                image.id(),
                image.imageIndex(),
                image.sectionHeadingPath(),
                image.sectionTitle(),
                image.markdownImageText(),
                image.imagePath(),
                image.altText(),
                image.surroundingText(),
                image.candidateScore(),
                image.selected(),
                image.imageType(),
                image.ocrText(),
                image.imageSummary(),
                image.importanceReason(),
                image.processingStatus()
        );
    }
}
