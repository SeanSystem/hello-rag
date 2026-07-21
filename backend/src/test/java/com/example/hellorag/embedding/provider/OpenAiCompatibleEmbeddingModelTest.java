package com.example.hellorag.embedding.provider;

import com.example.hellorag.embedding.provider.OpenAiCompatibleEmbeddingModel;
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

class OpenAiCompatibleEmbeddingModelTest {

    @Test
    void callsGiteeAiOpenAiCompatibleEmbeddingApi() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleEmbeddingModel model = new OpenAiCompatibleEmbeddingModel(
                builder,
                "Gitee AI",
                "test-token",
                "https://ai.gitee.example/v1",
                "Qwen3-Embedding-0.6B",
                1152
        );

        server.expect(once(), requestTo("https://ai.gitee.example/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-token"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "model": "Qwen3-Embedding-0.6B",
                          "input": ["first chunk", "second chunk"],
                          "encoding_format": "float",
                          "dimensions": 1152
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "object": "list",
                          "data": [
                            { "object": "embedding", "embedding": [0.1, 0.2, 0.3], "index": 0 },
                            { "object": "embedding", "embedding": [0.4, 0.5, 0.6], "index": 1 }
                          ],
                          "model": "Qwen3-Embedding-0.6B",
                          "usage": { "prompt_tokens": 4, "total_tokens": 4 }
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

    @Test
    void splitsInputsIntoGiteeAiBatchesOfTwentyFive() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleEmbeddingModel model = new OpenAiCompatibleEmbeddingModel(
                builder,
                "Gitee AI",
                "test-token",
                "https://ai.gitee.example/v1",
                "Qwen3-Embedding-8B",
                1152
        );
        List<String> inputs = java.util.stream.IntStream.range(0, 26)
                .mapToObj(index -> "chunk-" + index)
                .toList();

        server.expect(once(), requestTo("https://ai.gitee.example/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "model": "Qwen3-Embedding-8B",
                          "input": [
                            "chunk-0", "chunk-1", "chunk-2", "chunk-3", "chunk-4",
                            "chunk-5", "chunk-6", "chunk-7", "chunk-8", "chunk-9",
                            "chunk-10", "chunk-11", "chunk-12", "chunk-13", "chunk-14",
                            "chunk-15", "chunk-16", "chunk-17", "chunk-18", "chunk-19",
                            "chunk-20", "chunk-21", "chunk-22", "chunk-23", "chunk-24"
                          ]
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "object": "list",
                          "data": [
                            { "object": "embedding", "embedding": [0.0], "index": 0 },
                            { "object": "embedding", "embedding": [1.0], "index": 1 },
                            { "object": "embedding", "embedding": [2.0], "index": 2 },
                            { "object": "embedding", "embedding": [3.0], "index": 3 },
                            { "object": "embedding", "embedding": [4.0], "index": 4 },
                            { "object": "embedding", "embedding": [5.0], "index": 5 },
                            { "object": "embedding", "embedding": [6.0], "index": 6 },
                            { "object": "embedding", "embedding": [7.0], "index": 7 },
                            { "object": "embedding", "embedding": [8.0], "index": 8 },
                            { "object": "embedding", "embedding": [9.0], "index": 9 },
                            { "object": "embedding", "embedding": [10.0], "index": 10 },
                            { "object": "embedding", "embedding": [11.0], "index": 11 },
                            { "object": "embedding", "embedding": [12.0], "index": 12 },
                            { "object": "embedding", "embedding": [13.0], "index": 13 },
                            { "object": "embedding", "embedding": [14.0], "index": 14 },
                            { "object": "embedding", "embedding": [15.0], "index": 15 },
                            { "object": "embedding", "embedding": [16.0], "index": 16 },
                            { "object": "embedding", "embedding": [17.0], "index": 17 },
                            { "object": "embedding", "embedding": [18.0], "index": 18 },
                            { "object": "embedding", "embedding": [19.0], "index": 19 },
                            { "object": "embedding", "embedding": [20.0], "index": 20 },
                            { "object": "embedding", "embedding": [21.0], "index": 21 },
                            { "object": "embedding", "embedding": [22.0], "index": 22 },
                            { "object": "embedding", "embedding": [23.0], "index": 23 },
                            { "object": "embedding", "embedding": [24.0], "index": 24 }
                          ],
                          "model": "Qwen3-Embedding-8B"
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://ai.gitee.example/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "model": "Qwen3-Embedding-8B",
                          "input": ["chunk-25"]
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "object": "list",
                          "data": [
                            { "object": "embedding", "embedding": [25.0], "index": 0 }
                          ],
                          "model": "Qwen3-Embedding-8B"
                        }
                        """, MediaType.APPLICATION_JSON));

        EmbeddingResponse response = model.call(new EmbeddingRequest(inputs, null));

        assertThat(response.getResults()).hasSize(26);
        assertThat(response.getResults().get(0).getOutput()).containsExactly(0.0f);
        assertThat(response.getResults().get(0).getIndex()).isZero();
        assertThat(response.getResults().get(25).getOutput()).containsExactly(25.0f);
        assertThat(response.getResults().get(25).getIndex()).isEqualTo(25);
        server.verify();
    }

    @Test
    void callsSiliconFlowOpenAiCompatibleEmbeddingApi() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleEmbeddingModel model = new OpenAiCompatibleEmbeddingModel(
                builder,
                "SiliconFlow",
                "test-key",
                "https://api.siliconflow.example/v1",
                "Qwen/Qwen3-Embedding-8B",
                1152
        );

        server.expect(once(), requestTo("https://api.siliconflow.example/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "model": "Qwen/Qwen3-Embedding-8B",
                          "input": ["hello siliconflow"],
                          "encoding_format": "float",
                          "dimensions": 1152
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "object": "list",
                          "data": [
                            { "object": "embedding", "embedding": [0.7, 0.8], "index": 0 }
                          ],
                          "model": "Qwen/Qwen3-Embedding-8B",
                          "usage": { "prompt_tokens": 2, "total_tokens": 2 }
                        }
                        """, MediaType.APPLICATION_JSON));

        EmbeddingResponse response = model.call(new EmbeddingRequest(List.of("hello siliconflow"), null));

        assertThat(response.getResults()).hasSize(1);
        assertThat(response.getResults().get(0).getOutput()).containsExactly(0.7f, 0.8f);
        assertThat(response.getResults().get(0).getIndex()).isZero();
        server.verify();
    }

    @Test
    void omitsDimensionsForSiliconFlowModelsThatDoNotAcceptIt() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleEmbeddingModel model = new OpenAiCompatibleEmbeddingModel(
                builder,
                "SiliconFlow",
                "test-key",
                "https://api.siliconflow.example/v1",
                "BAAI/bge-m3",
                1024
        );

        server.expect(once(), requestTo("https://api.siliconflow.example/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "model": "BAAI/bge-m3",
                          "input": ["hello bge"],
                          "encoding_format": "float"
                        }
                        """, true))
                .andRespond(withSuccess("""
                        {
                          "object": "list",
                          "data": [
                            { "object": "embedding", "embedding": [0.1, 0.2], "index": 0 }
                          ],
                          "model": "BAAI/bge-m3"
                        }
                        """, MediaType.APPLICATION_JSON));

        EmbeddingResponse response = model.call(new EmbeddingRequest(List.of("hello bge"), null));

        assertThat(response.getResults()).hasSize(1);
        server.verify();
    }
}
