package com.example.hellorag.document.integration.mineru;

import com.example.hellorag.common.error.ExternalServiceException;
import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.integration.upload.SignedUrlUploader;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

@Component
public class RestMineruMarkdownClient implements MineruMarkdownClient {

    private static final Logger log = LoggerFactory.getLogger(RestMineruMarkdownClient.class);

    private static final int MARKDOWN_DOWNLOAD_MAX_ATTEMPTS = 8;
    private static final Duration MARKDOWN_DOWNLOAD_INITIAL_DELAY = Duration.ofMillis(500);
    private static final long MARKDOWN_DOWNLOAD_MAX_DELAY_MS = 8_000;
    private static final Pattern PDF_PAGE_PATTERN = Pattern.compile("/Type\\s*/Page(?!s)\\b");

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
        if (shouldUsePreciseApi(file)) {
            log.info("Routing document to MinerU precise API filename={} size={}", safeFilename(file), file.getSize());
            return parseWithPreciseApi(file);
        }

        try {
            return parseWithAgentApi(file);
        } catch (IllegalArgumentException ex) {
            if (isAgentLimitFailure(ex)) {
                log.info("MinerU Agent limit reached, falling back to precise API filename={} error={}",
                        safeFilename(file), ex.getMessage());
                return parseWithPreciseApi(file);
            }
            throw ex;
        }
    }

    private MineruMarkdownResult parseWithAgentApi(MultipartFile file) throws IOException {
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
        return new MineruMarkdownResult(done.taskId(), done.markdownUrl(), markdown, Map.of());
    }

    private MineruMarkdownResult parseWithPreciseApi(MultipartFile file) throws IOException {
        assertPreciseApiAvailable(file);
        MineruBatchUploadResponse created = createPreciseBatch(file);
        String batchId = created.data().batchId();
        String uploadUrl = firstUploadUrl(created);
        log.info("MinerU precise batch created batchId={} filename={}", batchId, safeFilename(file));

        uploadFile(uploadUrl, file);
        log.info("MinerU precise signed upload completed batchId={} filename={}", batchId, safeFilename(file));

        MineruExtractResult done = pollPreciseUntilDone(batchId);
        log.info("MinerU precise task done batchId={} zipUrl={}", batchId, done.fullZipUrl());

        ZipMarkdownResult zipMarkdown = downloadMarkdownFromZip(done.fullZipUrl());
        if (zipMarkdown.markdown() == null || zipMarkdown.markdown().isBlank()) {
            throw new IllegalStateException("MinerU precise API returned an empty Markdown file.");
        }
        return new MineruMarkdownResult(batchId, done.fullZipUrl(), zipMarkdown.markdown(), zipMarkdown.imageAssets());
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

    private MineruBatchUploadResponse createPreciseBatch(MultipartFile file) {
        String filename = safeFilename(file);
        MineruBatchUploadRequest request = new MineruBatchUploadRequest(
                List.of(new MineruBatchFile(filename)),
                properties.preciseModelVersion(),
                properties.language(),
                properties.enableTable(),
                properties.ocr(),
                properties.enableFormula()
        );

        MineruBatchUploadResponse response;
        try {
            response = restClient.post()
                    .uri(normalizedPreciseBaseUrl() + "/file-urls/batch")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", authorizationHeader())
                    .body(toJson(request))
                    .retrieve()
                    .body(MineruBatchUploadResponse.class);
        } catch (RestClientException ex) {
            log.warn("MinerU precise batch request failed endpoint={} filename={} error={}",
                    normalizedPreciseBaseUrl() + "/file-urls/batch", filename, ex.getMessage());
            throw new ExternalServiceException(
                    "MinerU precise batch creation is unavailable: " + normalizedPreciseBaseUrl() + "/file-urls/batch",
                    ex
            );
        }

        if (response == null || response.code() != 0 || response.data() == null) {
            log.warn("MinerU precise batch returned error filename={} code={} message={}",
                    filename, response == null ? null : response.code(), message(response));
            throw new IllegalArgumentException("MinerU precise batch creation failed: " + message(response));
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

    private MineruExtractResult pollPreciseUntilDone(String batchId) {
        Instant deadline = Instant.now().plus(properties.timeout());
        while (Instant.now().isBefore(deadline)) {
            MineruBatchResultResponse response;
            try {
                response = restClient.get()
                        .uri(normalizedPreciseBaseUrl() + "/extract-results/batch/" + batchId)
                        .header("Authorization", authorizationHeader())
                        .retrieve()
                        .body(MineruBatchResultResponse.class);
            } catch (RestClientException ex) {
                log.warn("MinerU precise polling request failed batchId={} error={}", batchId, ex.getMessage());
                throw new ExternalServiceException("MinerU precise polling is unavailable for batch " + batchId + ".", ex);
            }

            if (response == null || response.code() != 0 || response.data() == null) {
                log.warn("MinerU precise polling returned error batchId={} code={} message={}",
                        batchId, response == null ? null : response.code(), message(response));
                throw new IllegalArgumentException("MinerU precise polling failed: " + message(response));
            }

            MineruExtractResult result = firstExtractResult(response);
            log.info("MinerU precise polling batchId={} state={}", batchId, result.state());
            if ("done".equals(result.state())) {
                return result;
            }
            if ("failed".equals(result.state())) {
                log.warn("MinerU precise parse failed batchId={} error={}", batchId, result.errMsg());
                throw new IllegalArgumentException("MinerU precise parse failed: " + result.errMsg());
            }
            sleep(properties.pollInterval());
        }
        throw new IllegalStateException("MinerU precise parse timed out after " + properties.timeout().toSeconds() + " seconds.");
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

    private ZipMarkdownResult downloadMarkdownFromZip(String zipUrl) {
        byte[] zipBytes = downloadBytes(zipUrl);
        String markdown = null;
        Map<String, byte[]> imageAssets = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                byte[] content = zip.readAllBytes();
                if (entry.getName().endsWith("full.md")) {
                    markdown = new String(content, StandardCharsets.UTF_8);
                } else if (entry.getName().startsWith("images/")) {
                    imageAssets.put(entry.getName(), content);
                }
            }
        } catch (IOException ex) {
            throw new ExternalServiceException("MinerU precise result zip is unreadable: " + zipUrl, ex);
        }
        if (markdown == null) {
            throw new IllegalStateException("MinerU precise result zip does not contain full.md.");
        }
        return new ZipMarkdownResult(markdown, imageAssets);
    }

    private byte[] downloadBytes(String url) {
        String normalizedUrl = url == null ? "" : url.strip();
        try {
            return restClient.get()
                    .uri(normalizedUrl)
                    .retrieve()
                    .body(byte[].class);
        } catch (RestClientException ex) {
            log.warn("MinerU precise result zip download failed url={} error={}", normalizedUrl, ex.getMessage());
            throw new ExternalServiceException("MinerU precise result zip is unavailable: " + normalizedUrl, ex);
        }
    }

    private boolean shouldUsePreciseApi(MultipartFile file) throws IOException {
        if (file.getSize() > properties.agentMaxFileSizeBytes()) {
            return true;
        }
        OptionalInt pages = pdfPageCount(file);
        return pages.isPresent() && pages.getAsInt() > properties.agentMaxPages();
    }

    private OptionalInt pdfPageCount(MultipartFile file) throws IOException {
        String filename = safeFilename(file).toLowerCase(Locale.ROOT);
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!filename.endsWith(".pdf") && !contentType.contains("pdf")) {
            return OptionalInt.empty();
        }
        return countPdfPages(file.getBytes());
    }

    static OptionalInt countPdfPages(byte[] pdfBytes) {
        String pdfText = new String(pdfBytes, StandardCharsets.ISO_8859_1);
        Matcher matcher = PDF_PAGE_PATTERN.matcher(pdfText);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count == 0 ? OptionalInt.empty() : OptionalInt.of(count);
    }

    private boolean isAgentLimitFailure(IllegalArgumentException ex) {
        String message = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase(Locale.ROOT);
        return message.contains("page count exceeds")
                || message.contains("api limit")
                || message.contains("page_range")
                || message.contains("file size");
    }

    private void assertPreciseApiAvailable(MultipartFile file) throws IOException {
        if (!properties.preciseApiEnabled()) {
            throw new IllegalStateException("MinerU precise API token is required for files beyond the Agent API limits. "
                    + "Set MINERU_API_TOKEN and retry.");
        }
        if (file.getSize() > properties.preciseMaxFileSizeBytes()) {
            throw new IllegalArgumentException("Uploaded file exceeds MinerU precise API size limit.");
        }
        OptionalInt pages = pdfPageCount(file);
        if (pages.isPresent() && pages.getAsInt() > properties.preciseMaxPages()) {
            throw new IllegalArgumentException("Uploaded PDF exceeds MinerU precise API page limit.");
        }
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

    private String normalizedPreciseBaseUrl() {
        String baseUrl = properties.preciseBaseUrl();
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private String authorizationHeader() {
        return "Bearer " + properties.apiToken();
    }

    private String message(MineruApiResponse<?> response) {
        return response == null ? "empty response" : response.msg();
    }

    private String toJson(Object request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize MinerU task request.", ex);
        }
    }

    private String firstUploadUrl(MineruBatchUploadResponse response) {
        List<String> urls = response.data().fileUrls();
        if (urls == null || urls.isEmpty() || urls.get(0) == null || urls.get(0).isBlank()) {
            throw new IllegalArgumentException("MinerU precise batch did not return an upload URL.");
        }
        return urls.get(0);
    }

    private MineruExtractResult firstExtractResult(MineruBatchResultResponse response) {
        List<MineruExtractResult> results = response.data().extractResult();
        if (results == null || results.isEmpty()) {
            throw new IllegalArgumentException("MinerU precise polling did not return extract results.");
        }
        return results.get(0);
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

    private record MineruBatchUploadRequest(
            List<MineruBatchFile> files,
            @JsonProperty("model_version") String modelVersion,
            String language,
            @JsonProperty("enable_table") boolean enableTable,
            @JsonProperty("is_ocr") boolean ocr,
            @JsonProperty("enable_formula") boolean enableFormula
    ) {
    }

    private record MineruBatchFile(String name) {
    }

    private record MineruBatchUploadResponse(int code, String msg, MineruBatchUploadData data) implements MineruApiResponse<MineruBatchUploadData> {
    }

    private record MineruBatchUploadData(
            @JsonProperty("batch_id") String batchId,
            @JsonProperty("file_urls") List<String> fileUrls
    ) {
    }

    private record MineruBatchResultResponse(int code, String msg, MineruBatchResultData data) implements MineruApiResponse<MineruBatchResultData> {
    }

    private record MineruBatchResultData(
            @JsonProperty("batch_id") String batchId,
            @JsonProperty("extract_result") List<MineruExtractResult> extractResult
    ) {
    }

    private record MineruExtractResult(
            @JsonProperty("file_name") String fileName,
            String state,
            @JsonProperty("full_zip_url") String fullZipUrl,
            @JsonProperty("err_msg") String errMsg
    ) {
    }

    private record MineruTaskResponse(int code, String msg, MineruTaskData data) implements MineruApiResponse<MineruTaskData> {
    }

    private record ZipMarkdownResult(
            String markdown,
            Map<String, byte[]> imageAssets
    ) {
    }

    private record MineruTaskData(
            @JsonProperty("task_id") String taskId,
            String state,
            @JsonProperty("markdown_url") String markdownUrl,
            @JsonProperty("err_msg") String errMsg
    ) {
    }
}
