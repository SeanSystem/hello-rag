package com.example.hellorag.document.image;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.image.ImageUnderstandingRequest;
import com.example.hellorag.document.image.ImageUnderstandingResult;
import com.example.hellorag.document.image.SiliconFlowImageUnderstandingService;
import java.util.Base64;
import org.junit.jupiter.api.Test;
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

class SiliconFlowImageUnderstandingServiceTest {

    @Test
    void sendsMultimodalChatCompletionRequestToSiliconFlow() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ApplicationProperties properties = new ApplicationProperties(
                4,
                12,
                null,
                null,
                null,
                null,
                new ApplicationProperties.ImageProcessingProperties(
                        true,
                        0.6d,
                        20,
                        5,
                        true,
                        true,
                        3,
                        "https://api.siliconflow.cn/v1",
                        "sf-key",
                        "deepseek-ai/DeepSeek-OCR",
                        "Extract visible text and summarize the image for retrieval."
                )
        );
        SiliconFlowImageUnderstandingService service = new SiliconFlowImageUnderstandingService(builder, properties);
        String dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString("fake-image".getBytes());

        server.expect(once(), requestTo("https://api.siliconflow.cn/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sf-key"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "model": "deepseek-ai/DeepSeek-OCR",
                          "messages": [
                            {
                              "role": "user",
                              "content": [
                                {
                                  "type": "image_url",
                                  "image_url": {
                                    "url": "%s",
                                    "detail": "high"
                                  }
                                },
                                {
                                  "type": "text",
                                  "text": "Extract visible text and summarize the image for retrieval.\nReturn JSON with fields: imageType, ocrText, imageSummary, confidence.\nSection heading: Logs\nSurrounding text: 控制台报错截图如下"
                                }
                              ]
                            }
                          ]
                        }
                        """.formatted(dataUrl), false))
                .andRespond(withSuccess("""
                        {
                          "choices": [
                            {
                              "message": {
                                "content": "{\\"imageType\\":\\"screenshot\\",\\"ocrText\\":\\"ERROR 500\\",\\"imageSummary\\":\\"控制台报错截图\\",\\"confidence\\":0.91}"
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        ImageUnderstandingResult result = service.understand(new ImageUnderstandingRequest(
                "doc-1",
                "images/error.png",
                "",
                "Logs",
                "Logs",
                "控制台报错截图如下",
                "image/png",
                "fake-image".getBytes()
        ));

        assertThat(result.imageType()).isEqualTo("screenshot");
        assertThat(result.ocrText()).isEqualTo("ERROR 500");
        assertThat(result.imageSummary()).isEqualTo("控制台报错截图");
        assertThat(result.provider()).isEqualTo("siliconflow");
        server.verify();
    }
}
