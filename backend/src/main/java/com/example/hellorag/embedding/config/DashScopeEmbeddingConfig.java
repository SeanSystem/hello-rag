package com.example.hellorag.embedding.config;

import com.example.hellorag.embedding.provider.DashScopeMultimodalEmbeddingModel;
import com.example.hellorag.embedding.provider.OpenAiCompatibleEmbeddingModel;
import java.util.Locale;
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
    EmbeddingModel embeddingModel(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.openai.api-key}") String apiKey,
            @Value("${app.rag.dashscope.embedding-endpoint}") String endpoint,
            @Value("${spring.ai.openai.embedding.options.model}") String model,
            @Value("${app.rag.embedding.provider:dashscope}") String provider,
            @Value("${app.rag.gitee-ai.api-token:}") String giteeAiApiToken,
            @Value("${app.rag.gitee-ai.base-url:https://ai.gitee.com/v1}") String giteeAiBaseUrl,
            @Value("${app.rag.gitee-ai.embedding-model:Qwen3-Embedding-0.6B}") String giteeAiEmbeddingModel,
            @Value("${app.rag.siliconflow.api-key:}") String siliconFlowApiKey,
            @Value("${app.rag.siliconflow.base-url:https://api.siliconflow.cn/v1}") String siliconFlowBaseUrl,
            @Value("${app.rag.siliconflow.embedding-model:Qwen/Qwen3-Embedding-8B}") String siliconFlowEmbeddingModel,
            @Value("${spring.ai.vectorstore.milvus.embedding-dimension}") int dimension
    ) {
        String normalizedProvider = provider.toLowerCase(Locale.ROOT);
        if ("gitee".equals(normalizedProvider)) {
            if (giteeAiApiToken == null || giteeAiApiToken.isBlank()) {
                throw new IllegalStateException("Gitee AI embedding provider requires GITEE_AI_API_TOKEN.");
            }
            return new OpenAiCompatibleEmbeddingModel(restClientBuilder, "Gitee AI", giteeAiApiToken, giteeAiBaseUrl, giteeAiEmbeddingModel, dimension);
        }
        if ("siliconflow".equals(normalizedProvider)) {
            if (siliconFlowApiKey == null || siliconFlowApiKey.isBlank()) {
                throw new IllegalStateException("SiliconFlow embedding provider requires SILICONFLOW_API_KEY.");
            }
            return new OpenAiCompatibleEmbeddingModel(restClientBuilder, "SiliconFlow", siliconFlowApiKey, siliconFlowBaseUrl, siliconFlowEmbeddingModel, dimension);
        }
        return new DashScopeMultimodalEmbeddingModel(restClientBuilder, apiKey, endpoint, model, dimension);
    }
}
