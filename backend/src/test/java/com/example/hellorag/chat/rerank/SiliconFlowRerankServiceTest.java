package com.example.hellorag.chat.rerank;

import com.example.hellorag.chat.rerank.SiliconFlowRerankService;
import com.example.hellorag.config.ApplicationProperties;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SiliconFlowRerankServiceTest {

    @Test
    void canBeInstantiatedBySpringWithInjectedConstructor() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.registerBean(RestClient.Builder.class, () -> RestClient.builder());
        context.registerBean(ApplicationProperties.class, () -> new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(1400, 450, 100),
                new ApplicationProperties.HybridRetrievalProperties(4, 4, 60),
                new ApplicationProperties.RerankProperties(
                        true,
                        4,
                        "https://api.siliconflow.cn/v1",
                        "test-key",
                        "Qwen/Qwen3-Reranker-8B",
                        "Please rerank the documents based on the query."
                ),
                null,
                null
        ));
        context.register(SiliconFlowRerankService.class);

        try {
            context.refresh();
            assertThat(context.getBean(SiliconFlowRerankService.class)).isNotNull();
        } finally {
            context.close();
        }
    }

    @Test
    void reranksDocumentsUsingSiliconFlowResponseOrder() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ApplicationProperties properties = new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(1400, 450, 100),
                new ApplicationProperties.HybridRetrievalProperties(4, 4, 60),
                new ApplicationProperties.RerankProperties(
                        true,
                        4,
                        "https://api.siliconflow.cn/v1",
                        "test-key",
                        "Qwen/Qwen3-Reranker-8B",
                        "Please rerank the documents based on the query."
                ),
                null,
                null
        );
        SiliconFlowRerankService service = new SiliconFlowRerankService(builder, properties);

        server.expect(requestTo("https://api.siliconflow.cn/v1/rerank"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andRespond(withSuccess("""
                        {
                          "id": "rerank-1",
                          "results": [
                            { "index": 1, "relevance_score": 0.91 },
                            { "index": 0, "relevance_score": 0.66 }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<Document> reranked = service.rerank("how to install", List.of(
                new Document("doc one", Map.of("chunkId", "chunk-1", "title", "A")),
                new Document("doc two", Map.of("chunkId", "chunk-2", "title", "B"))
        ), 2);

        assertThat(reranked).extracting(document -> document.getMetadata().get("chunkId"))
                .containsExactly("chunk-2", "chunk-1");
        assertThat(reranked.get(0).getMetadata()).containsEntry("score", 0.91d);
        server.verify();
    }
}
