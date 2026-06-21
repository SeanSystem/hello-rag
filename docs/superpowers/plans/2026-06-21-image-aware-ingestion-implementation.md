# Image-Aware Ingestion Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement image-aware Markdown ingestion with raw/cleaned Markdown persistence, image extraction and filtering, and SiliconFlow `deepseek-ai/DeepSeek-OCR` integration for selected images.

**Architecture:** Extend the MinerU ingestion result to carry image assets, add a dedicated image-processing sub-pipeline before chunking, and persist both enriched Markdown and extracted image analysis results. Keep the existing chunking and retrieval pipeline intact by converting useful images into normalized text blocks before `MarkdownChunker`.

**Tech Stack:** Spring Boot, JDBC/H2 schema migrations, Spring `RestClient`, SiliconFlow `/chat/completions`, JUnit 5, Mockito

---

### Task 1: Add failing tests for image-aware ingestion

**Files:**
- Modify: `backend/src/test/java/com/example/hellorag/document/DocumentIngestionServiceTest.java`
- Create: `backend/src/test/java/com/example/hellorag/document/MarkdownImageExtractorTest.java`
- Create: `backend/src/test/java/com/example/hellorag/document/MarkdownImageEnricherTest.java`
- Create: `backend/src/test/java/com/example/hellorag/document/SiliconFlowImageUnderstandingServiceTest.java`

- [ ] Add a failing extractor test that parses Markdown image references and surrounding context.
- [ ] Add a failing enricher test that removes low-value images and replaces useful images with `[Image Insight]` blocks.
- [ ] Add a failing OCR client test that posts multimodal `chat/completions` requests to SiliconFlow with `deepseek-ai/DeepSeek-OCR`.
- [ ] Extend ingestion tests to expect raw Markdown, cleaned Markdown, image stats, and persisted extracted image rows.
- [ ] Run targeted document tests and verify failures are caused by missing image-aware implementation.

### Task 2: Add schema, domain models, and repository support

**Files:**
- Modify: `backend/src/main/resources/schema.sql`
- Modify: `backend/src/main/java/com/example/hellorag/document/StoredDocument.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentChunkRepository.java`
- Create: `backend/src/main/java/com/example/hellorag/document/StoredDocumentImage.java`

- [ ] Extend `rag_documents` with raw/cleaned Markdown and image stats fields.
- [ ] Create `rag_document_images`.
- [ ] Extend `StoredDocument` to hold the new fields.
- [ ] Extend `DocumentChunkRepository.save(...)` to persist image rows and new document fields.
- [ ] Add read-path support for image-aware document detail responses.

### Task 3: Implement image extraction, filtering, and enrichment

**Files:**
- Create: `backend/src/main/java/com/example/hellorag/document/MarkdownImageReference.java`
- Create: `backend/src/main/java/com/example/hellorag/document/ImageSelectionResult.java`
- Create: `backend/src/main/java/com/example/hellorag/document/ImageUnderstandingResult.java`
- Create: `backend/src/main/java/com/example/hellorag/document/MarkdownEnrichmentResult.java`
- Create: `backend/src/main/java/com/example/hellorag/document/MarkdownImageExtractor.java`
- Create: `backend/src/main/java/com/example/hellorag/document/MarkdownImageSelector.java`
- Create: `backend/src/main/java/com/example/hellorag/document/MarkdownImageEnricher.java`

- [ ] Extract Markdown image references, alt text, image path, and section context.
- [ ] Implement a rule-based selector for useful vs. low-value images.
- [ ] Implement Markdown enrichment that removes useless images and inserts normalized image insight blocks for useful images.
- [ ] Keep the enrichment output compatible with `MarkdownChunker` without requiring chunker changes.

### Task 4: Implement MinerU asset carrying and SiliconFlow OCR integration

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/document/MineruMarkdownResult.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/RestMineruMarkdownClient.java`
- Create: `backend/src/main/java/com/example/hellorag/document/DocumentImageUnderstandingService.java`
- Create: `backend/src/main/java/com/example/hellorag/document/SiliconFlowImageUnderstandingService.java`
- Modify: `backend/src/main/java/com/example/hellorag/config/ApplicationProperties.java`
- Modify: `backend/src/main/resources/application.yml`

- [ ] Extend `MineruMarkdownResult` to carry extracted image asset bytes when available.
- [ ] Update precise ZIP parsing to extract `images/*` assets alongside `full.md`.
- [ ] Add image-processing configuration, including enable switch, model name, base URL, API key, and thresholds.
- [ ] Implement a SiliconFlow multimodal client that sends image URL/base64 plus prompt to `/chat/completions`.
- [ ] Normalize OCR output into `imageType`, `ocrText`, and `imageSummary`.

### Task 5: Wire ingestion and expose document image analysis

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentIngestionService.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentChunksResponse.java`
- Create: `backend/src/main/java/com/example/hellorag/document/DocumentImageItem.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentController.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentListItem.java`

- [ ] Run extraction, selection, OCR, and enrichment before chunking in `DocumentIngestionService`.
- [ ] Persist raw Markdown, cleaned Markdown, image stats, and image rows.
- [ ] Return image analysis data from document detail APIs.
- [ ] Preserve backward compatibility for existing chat and chunk APIs.

### Task 6: Verify and restart

**Files:**
- No file changes expected

- [ ] Run targeted image-aware ingestion tests.
- [ ] Run the full backend suite.
- [ ] Restart the backend and verify startup on port `8080`.
