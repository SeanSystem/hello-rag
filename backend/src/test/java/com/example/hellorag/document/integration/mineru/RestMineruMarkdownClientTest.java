package com.example.hellorag.document.integration.mineru;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.integration.mineru.MineruMarkdownResult;
import com.example.hellorag.document.integration.mineru.RestMineruMarkdownClient;
import com.example.hellorag.document.integration.upload.SignedUrlUploader;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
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
    void fallsBackToPreciseApiWhenAgentReportsPageLimit() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RecordingSignedUrlUploader uploader = new RecordingSignedUrlUploader();
        RestMineruMarkdownClient client = new RestMineruMarkdownClient(builder.build(), new ObjectMapper(), uploader, properties());
        MockMultipartFile file = new MockMultipartFile("file", "long.pdf", "application/pdf", "pdf".getBytes());

        server.expect(once(), requestTo("https://mineru.example/api/v1/agent/parse/file"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "code": 0,
                          "msg": "ok",
                          "data": {
                            "task_id": "agent-task",
                            "file_url": "https://mineru.example/upload/agent.pdf"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://mineru.example/api/v1/agent/parse/agent-task"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "code": 0,
                          "msg": "ok",
                          "data": {
                            "task_id": "agent-task",
                            "state": "failed",
                            "err_msg": "file page count exceeds API limit (20 pages), please input page_range to specify the page range"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        expectPreciseParse(server, "long.pdf");

        MineruMarkdownResult result = client.parse(file);

        assertThat(result.taskId()).isEqualTo("batch-1");
        assertThat(result.markdownUrl()).isEqualTo("https://mineru.example/result/full.zip");
        assertThat(result.markdown()).isEqualTo("# Parsed by precise API\n");
        assertThat(uploader.signedUrls).containsExactly(
                "https://mineru.example/upload/agent.pdf",
                "https://mineru.example/upload/precise.pdf"
        );
        server.verify();
    }

    @Test
    void routesPdfOverAgentPageLimitDirectlyToPreciseApi() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RecordingSignedUrlUploader uploader = new RecordingSignedUrlUploader();
        RestMineruMarkdownClient client = new RestMineruMarkdownClient(builder.build(), new ObjectMapper(), uploader, properties());
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "long.pdf",
                "application/pdf",
                fakePdfWithPages(21)
        );

        expectPreciseParse(server, "long.pdf");

        MineruMarkdownResult result = client.parse(file);

        assertThat(result.taskId()).isEqualTo("batch-1");
        assertThat(result.markdown()).isEqualTo("# Parsed by precise API\n");
        assertThat(uploader.signedUrls).containsExactly("https://mineru.example/upload/precise.pdf");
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

    private void expectPreciseParse(MockRestServiceServer server, String filename) {
        server.expect(once(), requestTo("https://mineru.example/api/v4/file-urls/batch"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer mineru-token"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "files": [
                            {"name": "%s"}
                          ],
                          "model_version": "vlm",
                          "language": "ch",
                          "enable_table": true,
                          "is_ocr": false,
                          "enable_formula": true
                        }
                        """.formatted(filename)))
                .andRespond(withSuccess("""
                        {
                          "code": 0,
                          "msg": "ok",
                          "data": {
                            "batch_id": "batch-1",
                            "file_urls": ["https://mineru.example/upload/precise.pdf"]
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://mineru.example/api/v4/extract-results/batch/batch-1"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer mineru-token"))
                .andRespond(withSuccess("""
                        {
                          "code": 0,
                          "msg": "ok",
                          "data": {
                            "batch_id": "batch-1",
                            "extract_result": [
                              {
                                "file_name": "long.pdf",
                                "state": "done",
                                "full_zip_url": "https://mineru.example/result/full.zip"
                              }
                            ]
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://mineru.example/result/full.zip"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(zipWithFullMarkdown("# Parsed by precise API\n"), MediaType.APPLICATION_OCTET_STREAM));
    }

    private byte[] fakePdfWithPages(int pages) {
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        for (int i = 1; i <= pages; i++) {
            pdf.append(i).append(" 0 obj << /Type /Page /Parent 99 0 R >> endobj\n");
        }
        pdf.append("99 0 obj << /Type /Pages /Count ").append(pages).append(" >> endobj\n%%EOF");
        return pdf.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private byte[] zipWithFullMarkdown(String markdown) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                zip.putNextEntry(new ZipEntry("full.md"));
                zip.write(markdown.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            return bytes.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static final class RecordingSignedUrlUploader implements SignedUrlUploader {
        private String signedUrl;
        private java.util.List<String> signedUrls = new java.util.ArrayList<>();
        private byte[] content;

        @Override
        public void upload(String signedUrl, byte[] content) {
            this.signedUrl = signedUrl;
            this.signedUrls.add(signedUrl);
            this.content = content;
        }
    }

    private ApplicationProperties properties() {
        return new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(1400, 450, 100),
                null,
                null,
                new ApplicationProperties.MineruProperties(
                        "https://mineru.example/api/v1/agent",
                        Duration.ofSeconds(5),
                        Duration.ofMillis(100),
                        "ch",
                        true,
                        false,
                        true,
                        "https://mineru.example/api/v4",
                        "mineru-token",
                        "vlm",
                        10 * 1024 * 1024,
                        20,
                        200 * 1024 * 1024,
                        200,
                        new ApplicationProperties.MineruProxyProperties(null, null)
                ),
                null
        );
    }

    private Field field(Object target, String name) throws NoSuchFieldException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
