package com.example.hellorag.chat.rerank;

import com.example.hellorag.config.ApplicationProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class SiliconFlowRerankService implements RerankService {

    private static final Logger log = LoggerFactory.getLogger(SiliconFlowRerankService.class);

    private final RestClient restClient;
    private final ApplicationProperties.RerankProperties properties;

    @Autowired
    public SiliconFlowRerankService(RestClient.Builder restClientBuilder, ApplicationProperties applicationProperties) {
        this(restClientBuilder, applicationProperties.rerank());
    }

    SiliconFlowRerankService(RestClient.Builder restClientBuilder, ApplicationProperties.RerankProperties properties) {
        this.restClient = restClientBuilder
                .baseUrl(properties.baseUrl())
                .defaultHeader("Authorization", "Bearer " + properties.apiKey())
                .build();
        this.properties = properties;
    }

    @Override
    public List<Document> rerank(String query, List<Document> candidates, int topN) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        if (!properties.enabled()) {
            return candidates;
        }
        if (!properties.configured()) {
            log.warn("Rerank is enabled but no API key is configured; falling back to RRF results.");
            return candidates;
        }

        List<String> documents = candidates.stream()
                .map(Document::getText)
                .toList();

        RerankResponse response = restClient.post()
                .uri("/rerank")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new RerankRequest(
                        properties.model(),
                        query,
                        documents,
                        properties.instruction(),
                        Math.min(topN, candidates.size()),
                        false
                ))
                .retrieve()
                .body(RerankResponse.class);

        if (response == null || response.results() == null || response.results().isEmpty()) {
            log.warn("SiliconFlow rerank returned an empty response; falling back to RRF results.");
            return candidates;
        }

        Map<Integer, Document> byIndex = new LinkedHashMap<>();
        for (int i = 0; i < candidates.size(); i++) {
            byIndex.put(i, candidates.get(i));
        }

        List<Document> reranked = new ArrayList<>();
        for (RerankResult result : response.results()) {
            Document candidate = byIndex.get(result.index());
            if (candidate == null) {
                continue;
            }
            reranked.add(withScore(candidate, result.relevanceScore()));
        }

        return reranked.isEmpty() ? candidates : reranked;
    }

    private Document withScore(Document document, double score) {
        Map<String, Object> metadata = new HashMap<>(document.getMetadata());
        metadata.put("score", score);
        metadata.put("retrievalMethod", "rerank");
        return new Document(document.getText(), metadata);
    }

    private record RerankRequest(
            String model,
            String query,
            List<String> documents,
            String instruction,
            @JsonProperty("top_n") int topN,
            @JsonProperty("return_documents") boolean returnDocuments
    ) {
    }

    private record RerankResponse(
            String id,
            List<RerankResult> results
    ) {
    }

    private record RerankResult(
            int index,
            @JsonProperty("relevance_score") double relevanceScore
    ) {
    }
}
