package com.example.hellorag.document.integration.upload;

import com.example.hellorag.common.error.ExternalServiceException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JdkSignedUrlUploader implements SignedUrlUploader {

    private static final Logger log = LoggerFactory.getLogger(JdkSignedUrlUploader.class);

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Override
    public void upload(String signedUrl, byte[] content) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(signedUrl))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Signed upload failed status={} url={}", response.statusCode(), signedUrl);
                throw new ExternalServiceException("Signed upload failed with status " + response.statusCode() + ".");
            }
            log.info("Signed upload succeeded status={} urlHost={}", response.statusCode(), request.uri().getHost());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ExternalServiceException("Interrupted while uploading file to signed URL.", ex);
        }
    }
}
