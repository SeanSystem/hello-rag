package com.example.hellorag.document;

public record ImageSelectionResult(
        int imageIndex,
        boolean selected,
        double candidateScore,
        String importanceReason
) {
}
