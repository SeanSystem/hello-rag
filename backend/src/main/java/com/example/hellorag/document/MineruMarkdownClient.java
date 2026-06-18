package com.example.hellorag.document;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface MineruMarkdownClient {

    MineruMarkdownResult parse(MultipartFile file) throws IOException;
}

