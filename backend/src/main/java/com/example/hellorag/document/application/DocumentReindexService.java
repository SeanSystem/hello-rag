package com.example.hellorag.document.application;

import com.example.hellorag.document.api.ReindexResponse;
import com.example.hellorag.document.domain.StoredDocument;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.domain.StoredParentDocumentChunk;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

@Service
public class DocumentReindexService {

    private static final Logger log = LoggerFactory.getLogger(DocumentReindexService.class);

    private final VectorStore vectorStore;
    private final DocumentChunkRepository documentChunkRepository;

    public DocumentReindexService(VectorStore vectorStore, DocumentChunkRepository documentChunkRepository) {
        this.vectorStore = vectorStore;
        this.documentChunkRepository = documentChunkRepository;
    }

    public ReindexResponse reindexAll() {
        List<StoredDocument> documents = documentChunkRepository.findAllDocuments();
        List<Document> vectorDocuments = new ArrayList<>();

        for (StoredDocument document : documents) {
            Map<String, StoredParentDocumentChunk> parentsById = documentChunkRepository.findParentChunksByDocumentId(document.documentId()).stream()
                    .collect(java.util.stream.Collectors.toMap(StoredParentDocumentChunk::id, parent -> parent));
            for (StoredDocumentChunk chunk : documentChunkRepository.findChunksByDocumentId(document.documentId())) {
                StoredParentDocumentChunk parent = parentsById.get(chunk.parentId());
                vectorDocuments.add(new Document(chunk.content(), Map.ofEntries(
                        Map.entry("documentId", document.documentId()),
                        Map.entry("parentId", chunk.parentId()),
                        Map.entry("parentIndex", parent == null ? chunk.chunkIndex() : parent.parentIndex()),
                        Map.entry("chunkId", chunk.id()),
                        Map.entry("chunkIndex", chunk.chunkIndex()),
                        Map.entry("childIndex", chunk.childIndex()),
                        Map.entry("title", chunk.title()),
                        Map.entry("headingPath", chunk.headingPath()),
                        Map.entry("documentTitle", document.filename()),
                        Map.entry("markdownFilename", document.markdownFilename()),
                        Map.entry("mineruTaskId", document.mineruTaskId()),
                        Map.entry("markdownUrl", document.markdownUrl())
                )));
            }
        }

        if (!vectorDocuments.isEmpty()) {
            vectorStore.add(vectorDocuments);
        }
        log.info("Vector index rebuilt documents={} chunks={}", documents.size(), vectorDocuments.size());
        return new ReindexResponse(documents.size(), vectorDocuments.size());
    }
}
