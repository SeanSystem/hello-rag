package com.example.hellorag.embedding.provider;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

public class OpenAiCompatibleEmbeddingModel implements EmbeddingModel {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleEmbeddingModel.class);
    private static final int MAX_BATCH_SIZE = 25;

    private final RestClient restClient;
    private final String providerName;
    private final String model;
    private final int dimension;

    public OpenAiCompatibleEmbeddingModel(
            RestClient.Builder restClientBuilder,
            String providerName,
            String apiToken,
            String baseUrl,
            String model,
            int dimension
    ) {
        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiToken)
                .build();
        this.providerName = providerName;
        this.model = model;
        this.dimension = dimension;
        log.info("{} embedding model enabled model={} dimension={}", providerName, model, dimension);
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> inputs = request.getInstructions();
        if (inputs == null || inputs.isEmpty()) {
            throw new IllegalArgumentException("Embedding inputs must not be empty.");
        }
        List<String> normalizedInputs = inputs.stream()
                .filter(Objects::nonNull)
                .toList();

        List<Embedding> embeddings = new java.util.ArrayList<>(normalizedInputs.size());
        for (int start = 0; start < normalizedInputs.size(); start += MAX_BATCH_SIZE) {
            int end = Math.min(start + MAX_BATCH_SIZE, normalizedInputs.size());
            embeddings.addAll(callBatch(normalizedInputs.subList(start, end), start));
        }

        if (embeddings.size() != normalizedInputs.size()) {
            throw new IllegalStateException(providerName + " embedding count does not match input count.");
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        if (document == null || document.getText() == null) {
            throw new IllegalArgumentException("Document text must not be empty.");
        }
        return embed(document.getText());
    }

    @Override
    public int dimensions() {
        return dimension;
    }

    private List<Embedding> callBatch(List<String> inputs, int indexOffset) {
        GiteeAiEmbeddingResponse response = restClient.post()
                .uri("/embeddings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new GiteeAiEmbeddingRequest(model, inputs, "float", requestDimensions()))
                .retrieve()
                .body(GiteeAiEmbeddingResponse.class);

        if (response == null || response.data() == null) {
            throw new IllegalStateException(providerName + " embedding response is empty.");
        }

        return response.data().stream()
                .sorted(Comparator.comparingInt(GiteeAiEmbeddingItem::index))
                .map(item -> new Embedding(toFloatArray(item.embedding()), indexOffset + item.index()))
                .toList();
    }

    private float[] toFloatArray(List<Double> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalStateException(providerName + " returned an empty embedding.");
        }
        float[] result = new float[values.size()];
        for (int i = 0; i < values.size(); i++) {
            result[i] = values.get(i).floatValue();
        }
        return result;
    }

    private Integer requestDimensions() {
        if ("SiliconFlow".equals(providerName) && model.startsWith("BAAI/")) {
            return null;
        }
        return dimension;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record GiteeAiEmbeddingRequest(
            String model,
            List<String> input,
            @JsonProperty("encoding_format") String encodingFormat,
            Integer dimensions
    ) {
    }

    private record GiteeAiEmbeddingResponse(
            String object,
            List<GiteeAiEmbeddingItem> data,
            String model,
            GiteeAiEmbeddingUsage usage
    ) {
    }

    private record GiteeAiEmbeddingItem(
            String object,
            List<Double> embedding,
            int index
    ) {
    }

    private record GiteeAiEmbeddingUsage(
            @JsonProperty("prompt_tokens") Integer promptTokens,
            @JsonProperty("total_tokens") Integer totalTokens
    ) {
    }
}
