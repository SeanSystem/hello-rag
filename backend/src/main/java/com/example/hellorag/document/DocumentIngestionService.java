package com.example.hellorag.document;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final VectorStore vectorStore;
    private final MineruMarkdownClient mineruMarkdownClient;
    private final MarkdownChunker markdownChunker;

    public DocumentIngestionService(
            VectorStore vectorStore,
            MineruMarkdownClient mineruMarkdownClient,
            MarkdownChunker markdownChunker
    ) {
        this.vectorStore = vectorStore;
        this.mineruMarkdownClient = mineruMarkdownClient;
        this.markdownChunker = markdownChunker;
    }

    public UploadResponse ingest(MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file must not be empty.");
        }

        String documentId = UUID.randomUUID().toString();
        String filename = file.getOriginalFilename() == null ? "uploaded-document.txt" : file.getOriginalFilename();
        log.info("Document ingestion started documentId={} filename={} size={} contentType={}",
                documentId, filename, file.getSize(), file.getContentType());

        MineruMarkdownResult markdownResult = mineruMarkdownClient.parse(file);
        String markdownFilename = markdownFilename(filename);
        log.info("MinerU parsing completed documentId={} taskId={} markdownUrl={}",
                documentId, markdownResult.taskId(), markdownResult.markdownUrl());

        List<String> markdownChunks = markdownChunker.split(markdownResult.markdown());
        if (markdownChunks.isEmpty()) {
            throw new IllegalArgumentException("MinerU did not return readable Markdown content.");
        }
        log.info("Markdown chunking completed documentId={} chunks={}", documentId, markdownChunks.size());

        List<Document> chunks = markdownChunks.stream()
                .map(chunk -> new Document(chunk, Map.of(
                        "documentId", documentId,
                        "title", filename,
                        "markdownFilename", markdownFilename,
                        "mineruTaskId", markdownResult.taskId(),
                        "markdownUrl", markdownResult.markdownUrl()
                )))
                .toList();

        vectorStore.add(chunks);
        log.info("Vector store write completed documentId={} filename={} chunks={}",
                documentId, filename, chunks.size());
        return new UploadResponse(documentId, filename, markdownFilename, markdownResult.taskId(), chunks.size());
    }

    private String markdownFilename(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex > 0) {
            return filename.substring(0, dotIndex) + ".md";
        }
        return filename + ".md";
    }
}
