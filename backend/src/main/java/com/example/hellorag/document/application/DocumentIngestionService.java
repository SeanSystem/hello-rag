package com.example.hellorag.document.application;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.api.UploadResponse;
import com.example.hellorag.document.chunking.ChildChunkDraft;
import com.example.hellorag.document.chunking.ChunkingResult;
import com.example.hellorag.document.chunking.MarkdownChunker;
import com.example.hellorag.document.chunking.ParentChunkDraft;
import com.example.hellorag.document.domain.StoredDocument;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.domain.StoredDocumentImage;
import com.example.hellorag.document.domain.StoredParentDocumentChunk;
import com.example.hellorag.document.image.DocumentImageUnderstandingService;
import com.example.hellorag.document.image.ImageSelectionResult;
import com.example.hellorag.document.image.ImageUnderstandingRequest;
import com.example.hellorag.document.image.ImageUnderstandingResult;
import com.example.hellorag.document.image.MarkdownImageSelector;
import com.example.hellorag.document.integration.mineru.MineruMarkdownClient;
import com.example.hellorag.document.integration.mineru.MineruMarkdownResult;
import com.example.hellorag.document.markdown.MarkdownEnrichmentResult;
import com.example.hellorag.document.markdown.MarkdownImageEnricher;
import com.example.hellorag.document.markdown.MarkdownImageExtractor;
import com.example.hellorag.document.markdown.MarkdownImageReference;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final VectorStore vectorStore;
    private final MineruMarkdownClient mineruMarkdownClient;
    private final MarkdownChunker markdownChunker;
    private final DocumentChunkRepository documentChunkRepository;
    private final MarkdownImageExtractor markdownImageExtractor;
    private final MarkdownImageSelector markdownImageSelector;
    private final MarkdownImageEnricher markdownImageEnricher;
    private final DocumentImageUnderstandingService imageUnderstandingService;
    private final ApplicationProperties properties;

    public DocumentIngestionService(
            VectorStore vectorStore,
            MineruMarkdownClient mineruMarkdownClient,
            MarkdownChunker markdownChunker,
            DocumentChunkRepository documentChunkRepository,
            MarkdownImageExtractor markdownImageExtractor,
            MarkdownImageSelector markdownImageSelector,
            MarkdownImageEnricher markdownImageEnricher,
            DocumentImageUnderstandingService imageUnderstandingService,
            ApplicationProperties properties
    ) {
        this.vectorStore = vectorStore;
        this.mineruMarkdownClient = mineruMarkdownClient;
        this.markdownChunker = markdownChunker;
        this.documentChunkRepository = documentChunkRepository;
        this.markdownImageExtractor = markdownImageExtractor;
        this.markdownImageSelector = markdownImageSelector;
        this.markdownImageEnricher = markdownImageEnricher;
        this.imageUnderstandingService = imageUnderstandingService;
        this.properties = properties;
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

        List<MarkdownImageReference> imageReferences = markdownImageExtractor.extract(markdownResult.markdown()).stream()
                .limit(properties.images().maxImagesPerDocument())
                .toList();
        Map<Integer, ImageSelectionResult> selections = markdownImageSelector.select(imageReferences);
        Map<Integer, ImageUnderstandingResult> understandingByIndex = analyzeSelectedImages(documentId, imageReferences, selections, markdownResult.imageAssets());
        MarkdownEnrichmentResult enrichmentResult = markdownImageEnricher.enrich(
                markdownResult.markdown(),
                imageReferences,
                selections,
                understandingByIndex
        );

        ChunkingResult chunkingResult = markdownChunker.split(enrichmentResult.cleanedMarkdown());
        if (chunkingResult.children().isEmpty()) {
            throw new IllegalArgumentException("MinerU did not return readable Markdown content.");
        }
        log.info("Markdown chunking completed documentId={} parentChunks={} childChunks={}",
                documentId, chunkingResult.parents().size(), chunkingResult.children().size());

        StoredDocument storedDocument = new StoredDocument(
                documentId,
                filename,
                markdownFilename,
                markdownResult.taskId(),
                markdownResult.markdownUrl(),
                markdownResult.markdown(),
                enrichmentResult.cleanedMarkdown(),
                chunkingResult.children().size(),
                imageReferences.size(),
                enrichmentResult.selectedImages().size(),
                imageProcessingStatus(imageReferences, enrichmentResult.selectedImages(), understandingByIndex),
                Instant.now()
        );
        List<StoredParentDocumentChunk> storedParents = new ArrayList<>(chunkingResult.parents().size());
        for (int i = 0; i < chunkingResult.parents().size(); i++) {
            ParentChunkDraft parent = chunkingResult.parents().get(i);
            String parentId = UUID.randomUUID().toString();
            int childCount = (int) chunkingResult.children().stream()
                    .filter(child -> child.parentIndex() == parent.parentIndex())
                    .count();
            storedParents.add(new StoredParentDocumentChunk(
                    parentId,
                    documentId,
                    parent.parentIndex(),
                    parent.headingPath(),
                    parent.title(),
                    parent.content(),
                    parent.content().length(),
                    childCount
            ));
        }

        List<StoredDocumentChunk> storedChunks = new ArrayList<>(chunkingResult.children().size());
        List<Document> chunks = new ArrayList<>(chunkingResult.children().size());
        for (ChildChunkDraft child : chunkingResult.children()) {
            String chunk = child.content();
            String chunkId = UUID.randomUUID().toString();
            StoredParentDocumentChunk parent = storedParents.get(child.parentIndex());
            storedChunks.add(new StoredDocumentChunk(
                    chunkId,
                    documentId,
                    parent.id(),
                    child.chunkIndex(),
                    child.childIndex(),
                    child.headingPath(),
                    child.title(),
                    chunk,
                    chunk.length(),
                    child.startOffset(),
                    child.endOffset()
            ));
            chunks.add(new Document(chunk, Map.ofEntries(
                    Map.entry("documentId", documentId),
                    Map.entry("parentId", parent.id()),
                    Map.entry("parentIndex", parent.parentIndex()),
                    Map.entry("chunkId", chunkId),
                    Map.entry("chunkIndex", child.chunkIndex()),
                    Map.entry("childIndex", child.childIndex()),
                    Map.entry("title", child.title()),
                    Map.entry("headingPath", child.headingPath()),
                    Map.entry("documentTitle", filename),
                    Map.entry("markdownFilename", markdownFilename),
                    Map.entry("mineruTaskId", markdownResult.taskId()),
                    Map.entry("markdownUrl", markdownResult.markdownUrl())
            )));
        }

        vectorStore.add(chunks);
        log.info("Vector store write completed documentId={} filename={} chunks={}",
                documentId, filename, chunks.size());
        List<StoredDocumentImage> storedImages = toStoredImages(documentId, imageReferences, selections, understandingByIndex);
        documentChunkRepository.save(storedDocument, storedParents, storedChunks, storedImages);
        log.info("Document chunks persisted documentId={} parentChunks={} childChunks={}",
                documentId, storedParents.size(), storedChunks.size());
        return new UploadResponse(documentId, filename, markdownFilename, markdownResult.taskId(), chunks.size());
    }

    private Map<Integer, ImageUnderstandingResult> analyzeSelectedImages(
            String documentId,
            List<MarkdownImageReference> imageReferences,
            Map<Integer, ImageSelectionResult> selections,
            Map<String, byte[]> imageAssets
    ) {
        Map<Integer, ImageUnderstandingResult> results = new HashMap<>();
        List<Callable<ImageAnalysisOutcome>> tasks = new ArrayList<>();
        for (MarkdownImageReference reference : imageReferences) {
            ImageSelectionResult selection = selections.get(reference.imageIndex());
            if (selection == null || !selection.selected()) {
                continue;
            }
            byte[] bytes = imageAssets.get(reference.imagePath());
            if (bytes == null || bytes.length == 0) {
                continue;
            }
            tasks.add(() -> new ImageAnalysisOutcome(
                    reference.imageIndex(),
                    imageUnderstandingService.understand(new ImageUnderstandingRequest(
                            documentId,
                            reference.imagePath(),
                            reference.altText(),
                            reference.headingPath(),
                            reference.sectionTitle(),
                            reference.surroundingText(),
                            mimeType(reference.imagePath()),
                            bytes
                    ))
            ));
        }
        if (tasks.isEmpty()) {
            return results;
        }

        int parallelism = Math.min(properties.images().maxConcurrentRequests(), tasks.size());
        ExecutorService executor = Executors.newFixedThreadPool(parallelism);
        try {
            List<Future<ImageAnalysisOutcome>> futures = executor.invokeAll(tasks);
            for (Future<ImageAnalysisOutcome> future : futures) {
                try {
                    ImageAnalysisOutcome outcome = future.get();
                    results.put(outcome.imageIndex(), outcome.result());
                } catch (Exception ex) {
                    log.warn("Image understanding task failed documentId={} error={}", documentId, ex.getMessage());
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Image understanding interrupted documentId={}", documentId);
        } finally {
            executor.shutdown();
        }
        return results;
    }

    private record ImageAnalysisOutcome(
            int imageIndex,
            ImageUnderstandingResult result
    ) {
    }

    private List<StoredDocumentImage> toStoredImages(
            String documentId,
            List<MarkdownImageReference> references,
            Map<Integer, ImageSelectionResult> selections,
            Map<Integer, ImageUnderstandingResult> understandingByIndex
    ) {
        List<StoredDocumentImage> images = new ArrayList<>(references.size());
        Instant createdAt = Instant.now();
        for (MarkdownImageReference reference : references) {
            ImageSelectionResult selection = selections.get(reference.imageIndex());
            ImageUnderstandingResult understanding = understandingByIndex.get(reference.imageIndex());
            images.add(new StoredDocumentImage(
                    UUID.randomUUID().toString(),
                    documentId,
                    reference.imageIndex(),
                    reference.headingPath(),
                    reference.sectionTitle(),
                    reference.markdownImageText(),
                    reference.imagePath(),
                    reference.altText(),
                    reference.surroundingText(),
                    selection == null ? 0d : selection.candidateScore(),
                    selection != null && selection.selected(),
                    understanding == null ? null : understanding.imageType(),
                    understanding == null ? null : understanding.ocrText(),
                    understanding == null ? null : understanding.imageSummary(),
                    selection == null ? "" : selection.importanceReason(),
                    imageRowStatus(selection, understanding),
                    createdAt
            ));
        }
        return images;
    }

    private String imageProcessingStatus(
            List<MarkdownImageReference> references,
            List<MarkdownImageReference> selectedImages,
            Map<Integer, ImageUnderstandingResult> understandingByIndex
    ) {
        if (references.isEmpty()) {
            return "SKIPPED";
        }
        if (selectedImages.isEmpty()) {
            return "COMPLETED";
        }
        return selectedImages.size() == understandingByIndex.size() ? "COMPLETED" : "PARTIAL";
    }

    private String imageRowStatus(ImageSelectionResult selection, ImageUnderstandingResult understanding) {
        if (selection == null || !selection.selected()) {
            return "FILTERED_OUT";
        }
        return understanding == null ? "MISSING_RESOURCE" : "PROCESSED";
    }

    private String mimeType(String imagePath) {
        String normalized = imagePath == null ? "" : imagePath.toLowerCase();
        if (normalized.endsWith(".jpg") || normalized.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (normalized.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/png";
    }

    private String markdownFilename(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex > 0) {
            return filename.substring(0, dotIndex) + ".md";
        }
        return filename + ".md";
    }
}
