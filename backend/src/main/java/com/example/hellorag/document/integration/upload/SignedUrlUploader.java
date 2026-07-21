package com.example.hellorag.document.integration.upload;

import java.io.IOException;

public interface SignedUrlUploader {

    void upload(String signedUrl, byte[] content) throws IOException;
}

