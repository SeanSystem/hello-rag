package com.example.hellorag.document;

import java.io.IOException;

public interface SignedUrlUploader {

    void upload(String signedUrl, byte[] content) throws IOException;
}

