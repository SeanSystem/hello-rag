package com.example.hellorag.embedding.provider;

import com.example.hellorag.embedding.provider.DashScopeMultimodalEmbeddingModel;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class DashScopeMultimodalEmbeddingModelTest {

    @Test
    void callsDashScopeMultimodalEmbeddingApi() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DashScopeMultimodalEmbeddingModel model = new DashScopeMultimodalEmbeddingModel(
                builder,
                "test-key",
                "https://dashscope.example/api/v1/services/embeddings/multimodal-embedding/multimodal-embedding",
                "tongyi-embedding-vision-plus-2026-03-06",
                1152
        );

        server.expect(once(), requestTo("https://dashscope.example/api/v1/services/embeddings/multimodal-embedding/multimodal-embedding"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "model": "tongyi-embedding-vision-plus-2026-03-06",
                          "input": {
                            "contents": [
                              { "text": "first chunk" },
                              { "text": "second chunk" }
                            ]
                          },
                          "parameters": {
                            "dimension": 1152
                          }
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "output": {
                            "embeddings": [
                              { "type": "text", "embedding": [0.1, 0.2, 0.3] },
                              { "type": "text", "embedding": [0.4, 0.5, 0.6] }
                            ]
                          },
                          "usage": { "input_tokens": 4 },
                          "request_id": "req-1"
                        }
                        """, MediaType.APPLICATION_JSON));

        EmbeddingResponse response = model.call(new EmbeddingRequest(List.of("first chunk", "second chunk"), null));

        assertThat(response.getResults()).hasSize(2);
        assertThat(response.getResults().get(0).getOutput()).containsExactly(0.1f, 0.2f, 0.3f);
        assertThat(response.getResults().get(0).getIndex()).isZero();
        assertThat(response.getResults().get(1).getOutput()).containsExactly(0.4f, 0.5f, 0.6f);
        assertThat(response.getResults().get(1).getIndex()).isEqualTo(1);
        server.verify();
    }
}
