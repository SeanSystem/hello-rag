package com.example.hellorag.document.integration.mineru;

import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;

public interface MineruMarkdownClient {

    MineruMarkdownResult parse(MultipartFile file) throws IOException;
}

