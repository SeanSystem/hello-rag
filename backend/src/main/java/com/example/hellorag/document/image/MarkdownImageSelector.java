package com.example.hellorag.document.image;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.markdown.MarkdownImageReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class MarkdownImageSelector {

    private final ApplicationProperties properties;

    public MarkdownImageSelector(ApplicationProperties properties) {
        this.properties = properties;
    }

    public Map<Integer, ImageSelectionResult> select(List<MarkdownImageReference> references) {
        if (references == null || references.isEmpty()) {
            return Map.of();
        }

        List<ImageSelectionResult> scored = new ArrayList<>(references.size());
        for (MarkdownImageReference reference : references) {
            scored.add(score(reference));
        }

        int maxSelected = properties.images().maxSelectedImagesPerDocument();
        List<Integer> selectedIndexes = scored.stream()
                .filter(ImageSelectionResult::selected)
                .sorted(Comparator.comparingDouble(ImageSelectionResult::candidateScore).reversed())
                .limit(maxSelected)
                .map(ImageSelectionResult::imageIndex)
                .toList();

        Map<Integer, ImageSelectionResult> byIndex = new HashMap<>();
        for (ImageSelectionResult result : scored) {
            boolean selected = selectedIndexes.contains(result.imageIndex());
            byIndex.put(result.imageIndex(), new ImageSelectionResult(
                    result.imageIndex(),
                    selected,
                    result.candidateScore(),
                    result.importanceReason()
            ));
        }
        return byIndex;
    }

    private ImageSelectionResult score(MarkdownImageReference reference) {
        String context = (reference.headingPath() + "\n" + reference.sectionTitle() + "\n"
                + reference.altText() + "\n" + reference.surroundingText()).toLowerCase(Locale.ROOT);
        String combined = (context + "\n" + reference.imagePath()).toLowerCase(Locale.ROOT);
        double score = 0.0d;
        List<String> reasons = new ArrayList<>();

        if (containsAny(combined, "架构", "流程", "部署", "时序", "截图", "示意图", "报错", "console", "error")) {
            score += 0.65d;
            reasons.add("heading or surrounding text indicates technical figure");
        }
        if (!reference.altText().isBlank()) {
            score += 0.15d;
            reasons.add("alt text is present");
        }
        if (containsAny(context, "图", "图片", "界面", "页面", "表格", "公式", "figure", "image", "screenshot", "chart", "table")) {
            score += 0.25d;
            reasons.add("context references visual content");
        }
        if (containsAny(combined, "logo", "icon", "banner", "avatar", "二维码", "qr")) {
            score -= 0.65d;
            reasons.add("asset looks decorative");
        }
        if (reference.imagePath().toLowerCase(Locale.ROOT).contains("logo")) {
            score -= 0.35d;
        }
        if (containsAny(reference.surroundingText().toLowerCase(Locale.ROOT), "如下图", "如图所示", "见下图")) {
            score += 0.35d;
            reasons.add("surrounding text references the image");
        }

        double normalized = Math.max(0d, Math.min(1d, score));
        return new ImageSelectionResult(
                reference.imageIndex(),
                normalized >= properties.images().selectionThreshold(),
                normalized,
                reasons.isEmpty() ? "no strong signal" : String.join("; ", reasons)
        );
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
