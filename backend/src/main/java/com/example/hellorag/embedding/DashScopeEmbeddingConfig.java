package com.example.hellorag.embedding;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.client.RestClient;

@Configuration
public class DashScopeEmbeddingConfig {

    @Bean
    @Primary
    EmbeddingModel dashScopeMultimodalEmbeddingModel(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.openai.api-key}") String apiKey,
            @Value("${app.rag.dashscope.embedding-endpoint}") String endpoint,
            @Value("${spring.ai.openai.embedding.options.model}") String model,
            @Value("${spring.ai.vectorstore.milvus.embedding-dimension}") int dimension
    ) {
        return new DashScopeMultimodalEmbeddingModel(restClientBuilder, apiKey, endpoint, model, dimension);
    }
}
