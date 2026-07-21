package com.example.hellorag.document.api;

import com.example.hellorag.common.error.NotFoundException;
import com.example.hellorag.document.application.DocumentIngestionService;
import com.example.hellorag.document.application.DocumentReindexService;
import com.example.hellorag.document.domain.StoredDocument;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.io.IOException;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentIngestionService ingestionService;
    private final DocumentChunkRepository documentChunkRepository;
    private final DocumentReindexService reindexService;

    public DocumentController(
            DocumentIngestionService ingestionService,
            DocumentChunkRepository documentChunkRepository,
            DocumentReindexService reindexService
    ) {
        this.ingestionService = ingestionService;
        this.documentChunkRepository = documentChunkRepository;
        this.reindexService = reindexService;
    }

    @PostMapping("/upload")
    public UploadResponse upload(@RequestParam("file") MultipartFile file) throws IOException {
        return ingestionService.ingest(file);
    }

    @GetMapping
    public List<DocumentListItem> list() {
        return documentChunkRepository.findAllDocuments().stream()
                .map(DocumentListItem::from)
                .toList();
    }

    @PostMapping("/reindex")
    public ReindexResponse reindex() {
        return reindexService.reindexAll();
    }

    @GetMapping("/{documentId}/chunks")
    public DocumentChunksResponse chunks(@PathVariable String documentId) {
        StoredDocument document = documentChunkRepository.findDocumentById(documentId)
                .orElseThrow(() -> new NotFoundException("Document not found: " + documentId));
        List<ParentChunkItem> parents = documentChunkRepository.findParentChunksByDocumentId(documentId).stream()
                .map(ParentChunkItem::from)
                .toList();
        List<DocumentChunkItem> chunks = documentChunkRepository.findChunksByDocumentId(documentId).stream()
                .map(DocumentChunkItem::from)
                .toList();
        List<DocumentImageItem> images = documentChunkRepository.findImagesByDocumentId(documentId).stream()
                .map(DocumentImageItem::from)
                .toList();
        return new DocumentChunksResponse(DocumentListItem.from(document), parents, chunks, images);
    }
}
