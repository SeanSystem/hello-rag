package com.example.hellorag.document;

import com.example.hellorag.config.ApplicationProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RestMineruMarkdownClientTest {

    @Test
    void createsMineruTaskWithSnakeCaseJsonFields() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RecordingSignedUrlUploader uploader = new RecordingSignedUrlUploader();
        RestMineruMarkdownClient client = new RestMineruMarkdownClient(builder.build(), new ObjectMapper(), uploader, properties());
        MockMultipartFile file = new MockMultipartFile("file", "document.pdf", "application/pdf", "pdf".getBytes());

        server.expect(once(), requestTo("https://mineru.example/api/v1/agent/parse/file"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "file_name": "document.pdf",
                          "language": "ch",
                          "enable_table": true,
                          "is_ocr": false,
                          "enable_formula": true
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "code": 0,
                          "msg": "ok",
                          "data": {
                            "task_id": "task-1",
                            "file_url": "https://mineru.example/upload/task-1.pdf?Expires=1781854331&OSSAccessKeyId=test&Signature=a%2Fb%3D"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://mineru.example/api/v1/agent/parse/task-1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "code": 0,
                          "msg": "ok",
                          "data": {
                            "task_id": "task-1",
                            "state": "done",
                            "markdown_url": "https://mineru.example/result/full.md"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://mineru.example/result/full.md"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("# Parsed", MediaType.TEXT_MARKDOWN));

        MineruMarkdownResult result = client.parse(file);

        assertThat(result.markdown()).isEqualTo("# Parsed");
        assertThat(uploader.signedUrl).isEqualTo("https://mineru.example/upload/task-1.pdf?Expires=1781854331&OSSAccessKeyId=test&Signature=a%2Fb%3D");
        assertThat(uploader.content).isEqualTo("pdf".getBytes());
        server.verify();
    }

    @Test
    void retriesMarkdownDownloadWhenCdnIsNotReadyYet() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RecordingSignedUrlUploader uploader = new RecordingSignedUrlUploader();
        RestMineruMarkdownClient client = new RestMineruMarkdownClient(builder.build(), new ObjectMapper(), uploader, properties());
        MockMultipartFile file = new MockMultipartFile("file", "document.pdf", "application/pdf", "pdf".getBytes());

        server.expect(once(), requestTo("https://mineru.example/api/v1/agent/parse/file"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "code": 0,
                          "msg": "ok",
                          "data": {
                            "task_id": "task-1",
                            "file_url": "https://mineru.example/upload/task-1.pdf"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://mineru.example/api/v1/agent/parse/task-1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "code": 0,
                          "msg": "ok",
                          "data": {
                            "task_id": "task-1",
                            "state": "done",
                            "markdown_url": "https://mineru.example/result/full.md"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://mineru.example/result/full.md"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));
        server.expect(once(), requestTo("https://mineru.example/result/full.md"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("# Parsed", MediaType.TEXT_MARKDOWN));

        MineruMarkdownResult result = client.parse(file);

        assertThat(result.markdown()).isEqualTo("# Parsed");
        server.verify();
    }

    @Test
    void createsRequestFactoryWithConfiguredMineruProxy() throws Exception {
        SimpleClientHttpRequestFactory requestFactory = RestMineruMarkdownClient.requestFactory(
                Duration.ofSeconds(5),
                new ApplicationProperties.MineruProxyProperties("127.0.0.1", 7890)
        );

        Proxy proxy = (Proxy) field(requestFactory, "proxy").get(requestFactory);
        assertThat(proxy.type()).isEqualTo(Proxy.Type.HTTP);
        assertThat(proxy.address()).isEqualTo(new InetSocketAddress("127.0.0.1", 7890));
    }

    private static final class RecordingSignedUrlUploader implements SignedUrlUploader {
        private String signedUrl;
        private byte[] content;

        @Override
        public void upload(String signedUrl, byte[] content) {
            this.signedUrl = signedUrl;
            this.content = content;
        }
    }

    private ApplicationProperties properties() {
        return new ApplicationProperties(
                4,
                12,
                1000,
                150,
                new ApplicationProperties.MineruProperties(
                        "https://mineru.example/api/v1/agent",
                        Duration.ofSeconds(5),
                        Duration.ofMillis(100),
                        "ch",
                        true,
                        false,
                        true,
                        new ApplicationProperties.MineruProxyProperties(null, null)
                )
        );
    }

    private Field field(Object target, String name) throws NoSuchFieldException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
