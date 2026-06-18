package com.example.hellorag.document;

import com.example.hellorag.config.ApplicationProperties;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DocumentIngestionService {

    private final VectorStore vectorStore;
    private final ApplicationProperties properties;

    public DocumentIngestionService(VectorStore vectorStore, ApplicationProperties properties) {
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    public UploadResponse ingest(MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file must not be empty.");
        }

        String documentId = UUID.randomUUID().toString();
        String filename = file.getOriginalFilename() == null ? "uploaded-document.txt" : file.getOriginalFilename();
        String content = new String(file.getBytes(), StandardCharsets.UTF_8).trim();
        if (content.isBlank()) {
            throw new IllegalArgumentException("Uploaded file does not contain readable UTF-8 text.");
        }

        List<Document> chunks = split(content).stream()
                .map(chunk -> new Document(chunk, Map.of(
                        "documentId", documentId,
                        "title", filename
                )))
                .toList();

        vectorStore.add(chunks);
        return new UploadResponse(documentId, filename, chunks.size());
    }

    private List<String> split(String content) {
        int chunkSize = properties.chunkSize();
        int overlap = Math.min(properties.chunkOverlap(), chunkSize / 2);
        List<String> chunks = new ArrayList<>();

        int start = 0;
        while (start < content.length()) {
            int end = Math.min(content.length(), start + chunkSize);
            chunks.add(content.substring(start, end).trim());
            if (end == content.length()) {
                break;
            }
            start = Math.max(0, end - overlap);
        }
        return chunks.stream().filter(chunk -> !chunk.isBlank()).toList();
    }
}

