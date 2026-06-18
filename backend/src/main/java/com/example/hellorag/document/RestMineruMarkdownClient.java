package com.example.hellorag.document;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.common.ExternalServiceException;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.time.Duration;
import java.time.Instant;

@Component
public class RestMineruMarkdownClient implements MineruMarkdownClient {

    private static final Logger log = LoggerFactory.getLogger(RestMineruMarkdownClient.class);

    private static final int MARKDOWN_DOWNLOAD_MAX_ATTEMPTS = 8;
    private static final Duration MARKDOWN_DOWNLOAD_INITIAL_DELAY = Duration.ofMillis(500);
    private static final long MARKDOWN_DOWNLOAD_MAX_DELAY_MS = 8_000;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final SignedUrlUploader signedUrlUploader;
    private final ApplicationProperties.MineruProperties properties;

    @Autowired
    public RestMineruMarkdownClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            SignedUrlUploader signedUrlUploader,
            ApplicationProperties applicationProperties
    ) {
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(applicationProperties.mineru().timeout(), applicationProperties.mineru().proxy()))
                .build();
        this.objectMapper = objectMapper;
        this.signedUrlUploader = signedUrlUploader;
        this.properties = applicationProperties.mineru();
        if (this.properties.proxy().enabled()) {
            log.info("MinerU HTTP proxy enabled host={} port={}", this.properties.proxy().host(), this.properties.proxy().port());
        }
    }

    RestMineruMarkdownClient(
            RestClient restClient,
            ObjectMapper objectMapper,
            SignedUrlUploader signedUrlUploader,
            ApplicationProperties applicationProperties
    ) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
        this.signedUrlUploader = signedUrlUploader;
        this.properties = applicationProperties.mineru();
    }

    @Override
    public MineruMarkdownResult parse(MultipartFile file) throws IOException {
        MineruCreateTaskResponse created = createTask(file);
        log.info("MinerU task created taskId={} filename={}", created.data().taskId(), safeFilename(file));

        uploadFile(created.data().fileUrl(), file);
        log.info("MinerU signed upload completed taskId={} filename={}", created.data().taskId(), safeFilename(file));

        MineruTaskData done = pollUntilDone(created.data().taskId());
        log.info("MinerU task done taskId={} markdownUrl={}", done.taskId(), done.markdownUrl());

        String markdown = downloadMarkdown(done.markdownUrl());
        if (markdown == null || markdown.isBlank()) {
            throw new IllegalStateException("MinerU returned an empty Markdown file.");
        }
        return new MineruMarkdownResult(done.taskId(), done.markdownUrl(), markdown);
    }

    private MineruCreateTaskResponse createTask(MultipartFile file) {
        String filename = file.getOriginalFilename() == null ? "uploaded-document.pdf" : file.getOriginalFilename();
        MineruCreateTaskRequest request = new MineruCreateTaskRequest(
                filename,
                properties.language(),
                properties.enableTable(),
                properties.ocr(),
                properties.enableFormula()
        );

        MineruCreateTaskResponse response;
        try {
            response = restClient.post()
                    .uri(normalizedBaseUrl() + "/parse/file")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toJson(request))
                    .retrieve()
                    .body(MineruCreateTaskResponse.class);
        } catch (RestClientException ex) {
            log.warn("MinerU task creation request failed endpoint={} filename={} error={}",
                    normalizedBaseUrl() + "/parse/file", filename, ex.getMessage());
            throw new ExternalServiceException("MinerU task creation is unavailable: " + normalizedBaseUrl() + "/parse/file", ex);
        }

        if (response == null || response.code() != 0 || response.data() == null) {
            log.warn("MinerU task creation returned error filename={} code={} message={}",
                    filename, response == null ? null : response.code(), message(response));
            throw new IllegalArgumentException("MinerU task creation failed: " + message(response));
        }
        return response;
    }

    private void uploadFile(String fileUrl, MultipartFile file) throws IOException {
        signedUrlUploader.upload(fileUrl, file.getBytes());
    }

    private MineruTaskData pollUntilDone(String taskId) {
        Instant deadline = Instant.now().plus(properties.timeout());
        while (Instant.now().isBefore(deadline)) {
            MineruTaskResponse response;
            try {
                response = restClient.get()
                        .uri(normalizedBaseUrl() + "/parse/" + taskId)
                        .retrieve()
                        .body(MineruTaskResponse.class);
            } catch (RestClientException ex) {
                log.warn("MinerU polling request failed taskId={} error={}", taskId, ex.getMessage());
                throw new ExternalServiceException("MinerU polling is unavailable for task " + taskId + ".", ex);
            }

            if (response == null || response.code() != 0 || response.data() == null) {
                log.warn("MinerU polling returned error taskId={} code={} message={}",
                        taskId, response == null ? null : response.code(), message(response));
                throw new IllegalArgumentException("MinerU polling failed: " + message(response));
            }

            MineruTaskData data = response.data();
            log.info("MinerU polling taskId={} state={}", taskId, data.state());
            if ("done".equals(data.state())) {
                return data;
            }
            if ("failed".equals(data.state())) {
                log.warn("MinerU parse failed taskId={} error={}", taskId, data.errMsg());
                throw new IllegalArgumentException("MinerU parse failed: " + data.errMsg());
            }
            sleep(properties.pollInterval());
        }
        throw new IllegalStateException("MinerU parse timed out after " + properties.timeout().toSeconds() + " seconds.");
    }

    private String downloadMarkdown(String markdownUrl) {
        String normalizedMarkdownUrl = markdownUrl == null ? "" : markdownUrl.strip();
        Duration retryDelay = MARKDOWN_DOWNLOAD_INITIAL_DELAY;
        Exception lastFailure = null;

        for (int attempt = 1; attempt <= MARKDOWN_DOWNLOAD_MAX_ATTEMPTS; attempt++) {
            try {
                log.info("Downloading MinerU Markdown attempt={} url={}", attempt, normalizedMarkdownUrl);
                String markdown = restClient.get()
                        .uri(normalizedMarkdownUrl)
                        .retrieve()
                        .body(String.class);
                if (markdown != null && !markdown.isBlank()) {
                    return markdown;
                }
                lastFailure = new IllegalStateException("MinerU CDN returned an empty Markdown file.");
                log.warn("MinerU Markdown download returned empty content attempt={} url={}",
                        attempt, normalizedMarkdownUrl);
            } catch (RestClientException ex) {
                lastFailure = ex;
                log.warn("MinerU Markdown download failed attempt={} url={} error={}",
                        attempt, normalizedMarkdownUrl, ex.getMessage());
            }

            if (attempt < MARKDOWN_DOWNLOAD_MAX_ATTEMPTS) {
                sleep(retryDelay);
                retryDelay = Duration.ofMillis(Math.min(retryDelay.toMillis() * 2, MARKDOWN_DOWNLOAD_MAX_DELAY_MS));
            }
        }

        throw new ExternalServiceException(
                "MinerU Markdown result is unavailable after " + MARKDOWN_DOWNLOAD_MAX_ATTEMPTS
                        + " attempts: " + normalizedMarkdownUrl,
                lastFailure
        );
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

    private String toJson(MineruCreateTaskRequest request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize MinerU task request.", ex);
        }
    }

    private String safeFilename(MultipartFile file) {
        return file.getOriginalFilename() == null ? "uploaded-document.pdf" : file.getOriginalFilename();
    }

    static SimpleClientHttpRequestFactory requestFactory(Duration timeout, ApplicationProperties.MineruProxyProperties proxyProperties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        if (proxyProperties != null && proxyProperties.enabled()) {
            requestFactory.setProxy(new Proxy(
                    Proxy.Type.HTTP,
                    new InetSocketAddress(proxyProperties.host(), proxyProperties.port())
            ));
        }
        return requestFactory;
    }

    private interface MineruApiResponse<T> {
        int code();

        String msg();

        T data();
    }

    private record MineruCreateTaskRequest(
            @JsonProperty("file_name") String fileName,
            String language,
            @JsonProperty("enable_table") boolean enableTable,
            @JsonProperty("is_ocr") boolean ocr,
            @JsonProperty("enable_formula") boolean enableFormula
    ) {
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
