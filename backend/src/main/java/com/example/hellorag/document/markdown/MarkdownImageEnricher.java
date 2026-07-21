package com.example.hellorag.document.markdown;

import com.example.hellorag.document.image.ImageSelectionResult;
import com.example.hellorag.document.image.ImageUnderstandingResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class MarkdownImageEnricher {

    public MarkdownEnrichmentResult enrich(
            String markdown,
            List<MarkdownImageReference> references,
            Map<Integer, ImageSelectionResult> selections,
            Map<Integer, ImageUnderstandingResult> understanding
    ) {
        if (markdown == null || markdown.isBlank() || references == null || references.isEmpty()) {
            return new MarkdownEnrichmentResult(markdown == null ? "" : markdown, List.of(), List.of());
        }

        String cleanedMarkdown = markdown;
        List<MarkdownImageReference> selectedImages = new ArrayList<>();
        List<MarkdownImageReference> filteredOutImages = new ArrayList<>();
        for (MarkdownImageReference reference : references) {
            ImageSelectionResult selection = selections.get(reference.imageIndex());
            if (selection == null || !selection.selected()) {
                cleanedMarkdown = cleanedMarkdown.replace(reference.markdownImageText(), "").replace("\n\n\n", "\n\n");
                filteredOutImages.add(reference);
                continue;
            }

            ImageUnderstandingResult result = understanding.get(reference.imageIndex());
            String replacement = insightBlock(result);
            cleanedMarkdown = cleanedMarkdown.replace(reference.markdownImageText(), replacement);
            selectedImages.add(reference);
        }

        return new MarkdownEnrichmentResult(cleanedMarkdown.trim(), selectedImages, filteredOutImages);
    }

    private String insightBlock(ImageUnderstandingResult result) {
        if (result == null) {
            return "[Image Insight]\nType: unknown\nSummary: Image was selected but no analysis result is available.";
        }
        StringBuilder builder = new StringBuilder("[Image Insight]");
        builder.append("\nType: ").append(blankToUnknown(result.imageType()));
        if (result.imageSummary() != null && !result.imageSummary().isBlank()) {
            builder.append("\nSummary: ").append(result.imageSummary().trim());
        }
        if (result.ocrText() != null && !result.ocrText().isBlank()) {
            builder.append("\nOCR: ").append(result.ocrText().trim());
        }
        return builder.toString();
    }

    private String blankToUnknown(String text) {
        return text == null || text.isBlank() ? "unknown" : text.trim();
    }
}
