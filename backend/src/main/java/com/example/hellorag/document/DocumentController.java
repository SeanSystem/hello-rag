package com.example.hellorag.document;

import com.example.hellorag.common.NotFoundException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentIngestionService ingestionService;
    private final DocumentChunkRepository documentChunkRepository;

    public DocumentController(DocumentIngestionService ingestionService, DocumentChunkRepository documentChunkRepository) {
        this.ingestionService = ingestionService;
        this.documentChunkRepository = documentChunkRepository;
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

    @GetMapping("/{documentId}/chunks")
    public DocumentChunksResponse chunks(@PathVariable String documentId) {
        StoredDocument document = documentChunkRepository.findDocumentById(documentId)
                .orElseThrow(() -> new NotFoundException("Document not found: " + documentId));
        List<DocumentChunkItem> chunks = documentChunkRepository.findChunksByDocumentId(documentId).stream()
                .map(DocumentChunkItem::from)
                .toList();
        return new DocumentChunksResponse(DocumentListItem.from(document), chunks);
    }
}
