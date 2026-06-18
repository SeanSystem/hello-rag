package com.example.hellorag.document;

import com.example.hellorag.config.ApplicationProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Component
public class RestMineruMarkdownClient implements MineruMarkdownClient {

    private final RestClient restClient;
    private final ApplicationProperties.MineruProperties properties;

    public RestMineruMarkdownClient(RestClient.Builder restClientBuilder, ApplicationProperties applicationProperties) {
        this.restClient = restClientBuilder.build();
        this.properties = applicationProperties.mineru();
    }

    @Override
    public MineruMarkdownResult parse(MultipartFile file) throws IOException {
        MineruCreateTaskResponse created = createTask(file);
        uploadFile(created.data().fileUrl(), file);
        MineruTaskData done = pollUntilDone(created.data().taskId());
        String markdown = downloadMarkdown(done.markdownUrl());
        if (markdown == null || markdown.isBlank()) {
            throw new IllegalStateException("MinerU returned an empty Markdown file.");
        }
        return new MineruMarkdownResult(done.taskId(), done.markdownUrl(), markdown);
    }

    private MineruCreateTaskResponse createTask(MultipartFile file) {
        String filename = file.getOriginalFilename() == null ? "uploaded-document.pdf" : file.getOriginalFilename();
        Map<String, Object> body = Map.of(
                "file_name", filename,
                "language", properties.language(),
                "enable_table", properties.enableTable(),
                "is_ocr", properties.ocr(),
                "enable_formula", properties.enableFormula()
        );

        MineruCreateTaskResponse response = restClient.post()
                .uri(normalizedBaseUrl() + "/parse/file")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(MineruCreateTaskResponse.class);

        if (response == null || response.code() != 0 || response.data() == null) {
            throw new IllegalStateException("MinerU task creation failed: " + message(response));
        }
        return response;
    }

    private void uploadFile(String fileUrl, MultipartFile file) throws IOException {
        restClient.put()
                .uri(fileUrl)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(file.getBytes())
                .retrieve()
                .toBodilessEntity();
    }

    private MineruTaskData pollUntilDone(String taskId) {
        Instant deadline = Instant.now().plus(properties.timeout());
        while (Instant.now().isBefore(deadline)) {
            MineruTaskResponse response = restClient.get()
                    .uri(normalizedBaseUrl() + "/parse/" + taskId)
                    .retrieve()
                    .body(MineruTaskResponse.class);

            if (response == null || response.code() != 0 || response.data() == null) {
                throw new IllegalStateException("MinerU polling failed: " + message(response));
            }

            MineruTaskData data = response.data();
            if ("done".equals(data.state())) {
                return data;
            }
            if ("failed".equals(data.state())) {
                throw new IllegalStateException("MinerU parse failed: " + data.errMsg());
            }
            sleep(properties.pollInterval());
        }
        throw new IllegalStateException("MinerU parse timed out after " + properties.timeout().toSeconds() + " seconds.");
    }

    private String downloadMarkdown(String markdownUrl) {
        return restClient.get()
                .uri(markdownUrl)
                .retrieve()
                .body(String.class);
    }

    private void sleep(Duration duration) {
        try {
            Thread.sleep(Math.max(100, duration.toMillis()));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for MinerU result.", ex);
        }
    }

    private String normalizedBaseUrl() {
        String baseUrl = properties.baseUrl();
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private String message(MineruApiResponse<?> response) {
        return response == null ? "empty response" : response.msg();
    }

    private interface MineruApiResponse<T> {
        int code();

        String msg();

        T data();
    }

    private record MineruCreateTaskResponse(int code, String msg, MineruCreateTaskData data) implements MineruApiResponse<MineruCreateTaskData> {
    }

    private record MineruCreateTaskData(
            @JsonProperty("task_id") String taskId,
            @JsonProperty("file_url") String fileUrl
    ) {
    }

    private record MineruTaskResponse(int code, String msg, MineruTaskData data) implements MineruApiResponse<MineruTaskData> {
    }

    private record MineruTaskData(
            @JsonProperty("task_id") String taskId,
            String state,
            @JsonProperty("markdown_url") String markdownUrl,
            @JsonProperty("err_msg") String errMsg
    ) {
    }
}

