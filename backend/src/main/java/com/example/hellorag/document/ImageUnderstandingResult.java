package com.example.hellorag.document;

public record ImageUnderstandingResult(
        String imageType,
        String ocrText,
        String imageSummary,
        Double confidence,
        String provider
) {
}
