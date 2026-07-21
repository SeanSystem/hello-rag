package com.example.hellorag.embedding.provider;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

public class DashScopeMultimodalEmbeddingModel implements EmbeddingModel {

    private static final Logger log = LoggerFactory.getLogger(DashScopeMultimodalEmbeddingModel.class);

    private final RestClient restClient;
    private final String model;
    private final int dimension;

    public DashScopeMultimodalEmbeddingModel(
            RestClient.Builder restClientBuilder,
            String apiKey,
            String endpoint,
            String model,
            int dimension
    ) {
        this.restClient = restClientBuilder
                .baseUrl(endpoint)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
        this.model = model;
        this.dimension = dimension;
        log.info("DashScope multimodal embedding model enabled model={} dimension={}", model, dimension);
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> inputs = request.getInstructions();
        if (inputs == null || inputs.isEmpty()) {
            throw new IllegalArgumentException("Embedding inputs must not be empty.");
        }

        DashScopeEmbeddingResponse response = restClient.post()
                .contentType(MediaType.APPLICATION_JSON)
                .body(new DashScopeEmbeddingRequest(
                        model,
                        new DashScopeEmbeddingInput(inputs.stream()
                                .filter(Objects::nonNull)
                                .map(DashScopeEmbeddingContent::new)
                                .toList()),
                        new DashScopeEmbeddingParameters(dimension)))
                .retrieve()
                .body(DashScopeEmbeddingResponse.class);

        if (response == null || response.output() == null || response.output().embeddings() == null) {
            throw new IllegalStateException("DashScope embedding response is empty.");
        }

        List<Embedding> embeddings = IntStream.range(0, response.output().embeddings().size())
                .mapToObj(index -> new Embedding(toFloatArray(response.output().embeddings().get(index).embedding()), index))
                .toList();

        if (embeddings.size() != inputs.size()) {
            throw new IllegalStateException("DashScope embedding count does not match input count.");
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

    private float[] toFloatArray(List<Double> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalStateException("DashScope returned an empty embedding.");
        }
        float[] result = new float[values.size()];
        for (int i = 0; i < values.size(); i++) {
            result[i] = values.get(i).floatValue();
        }
        return result;
    }

    private record DashScopeEmbeddingRequest(
            String model,
            DashScopeEmbeddingInput input,
            DashScopeEmbeddingParameters parameters
    ) {
    }

    private record DashScopeEmbeddingInput(List<DashScopeEmbeddingContent> contents) {
    }

    private record DashScopeEmbeddingContent(String text) {
    }

    private record DashScopeEmbeddingParameters(int dimension) {
    }

    private record DashScopeEmbeddingResponse(
            DashScopeEmbeddingOutput output,
            DashScopeEmbeddingUsage usage,
            @JsonProperty("request_id") String requestId
    ) {
    }

    private record DashScopeEmbeddingOutput(List<DashScopeEmbeddingItem> embeddings) {
    }

    private record DashScopeEmbeddingItem(String type, List<Double> embedding) {
    }

    private record DashScopeEmbeddingUsage(@JsonProperty("input_tokens") Integer inputTokens) {
    }
}
