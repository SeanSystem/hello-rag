package com.example.hellorag.document;

import com.example.hellorag.common.ExternalServiceException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@Component
public class JdkSignedUrlUploader implements SignedUrlUploader {

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Override
    public void upload(String signedUrl, byte[] content) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(signedUrl))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ExternalServiceException("Signed upload failed with status " + response.statusCode() + ".");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ExternalServiceException("Interrupted while uploading file to signed URL.", ex);
        }
    }
}
