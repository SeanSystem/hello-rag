package com.example.hellorag.document;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final VectorStore vectorStore;
    private final MineruMarkdownClient mineruMarkdownClient;
    private final MarkdownChunker markdownChunker;
    private final DocumentChunkRepository documentChunkRepository;

    public DocumentIngestionService(
            VectorStore vectorStore,
            MineruMarkdownClient mineruMarkdownClient,
            MarkdownChunker markdownChunker,
            DocumentChunkRepository documentChunkRepository
    ) {
        this.vectorStore = vectorStore;
        this.mineruMarkdownClient = mineruMarkdownClient;
        this.markdownChunker = markdownChunker;
        this.documentChunkRepository = documentChunkRepository;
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

        StoredDocument storedDocument = new StoredDocument(
                documentId,
                filename,
                markdownFilename,
                markdownResult.taskId(),
                markdownResult.markdownUrl(),
                markdownChunks.size(),
                Instant.now()
        );
        List<StoredDocumentChunk> storedChunks = new ArrayList<>(markdownChunks.size());
        List<Document> chunks = new ArrayList<>(markdownChunks.size());
        for (int i = 0; i < markdownChunks.size(); i++) {
            String chunk = markdownChunks.get(i);
            String chunkId = UUID.randomUUID().toString();
            storedChunks.add(new StoredDocumentChunk(
                    chunkId,
                    documentId,
                    i,
                    chunk,
                    chunk.length()
            ));
            chunks.add(new Document(chunk, Map.of(
                        "documentId", documentId,
                        "chunkId", chunkId,
                        "chunkIndex", i,
                        "title", filename,
                        "markdownFilename", markdownFilename,
                        "mineruTaskId", markdownResult.taskId(),
                        "markdownUrl", markdownResult.markdownUrl()
                )));
        }

        vectorStore.add(chunks);
        log.info("Vector store write completed documentId={} filename={} chunks={}",
                documentId, filename, chunks.size());
        documentChunkRepository.save(storedDocument, storedChunks);
        log.info("Document chunks persisted documentId={} chunks={}", documentId, storedChunks.size());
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
