package com.example.hellorag.document.image;


public record ImageUnderstandingResult(
        String imageType,
        String ocrText,
        String imageSummary,
        Double confidence,
        String provider
) {
}
