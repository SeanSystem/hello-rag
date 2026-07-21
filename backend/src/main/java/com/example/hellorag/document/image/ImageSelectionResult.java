package com.example.hellorag.document.image;


public record ImageSelectionResult(
        int imageIndex,
        boolean selected,
        double candidateScore,
        String importanceReason
) {
}
