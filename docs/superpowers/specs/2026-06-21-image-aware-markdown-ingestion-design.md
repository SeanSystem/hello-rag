# Image-Aware Markdown Ingestion Design

**Goal**

Enhance the current MinerU -> Markdown -> chunking ingestion pipeline so low-value image references are filtered out, while high-value images are converted into searchable text and merged back into RAG chunks.

## Current State

The current backend stores:

- document metadata in `rag_documents`
- parent chunks in `rag_document_parent_chunks`
- child chunks in `rag_document_chunks`

The current ingestion flow is:

1. `RestMineruMarkdownClient` downloads MinerU `full.md`
2. `DocumentIngestionService` calls `MarkdownChunker.split(markdown)`
3. parent/child chunks are stored and child chunks are written to the vector store

Important limitations:

- original raw Markdown is not persisted
- Markdown image references like `![](images/xxx.jpg)` are treated as plain text
- image files are not analyzed
- chunk text may contain useless image paths
- image-only knowledge is not retrievable

## Target Outcome

The upgraded pipeline should:

1. persist raw and cleaned Markdown
2. extract Markdown image references before chunking
3. classify image references into low-value vs. high-value
4. run OCR/caption only on high-value images
5. attach image understanding results back to nearby sections
6. remove or replace useless image references before chunking
7. make image-derived knowledge searchable in lexical retrieval, vector retrieval, rerank, and final answer generation

## Design Choice

Use a two-stage image pipeline:

1. rule-based candidate filtering
2. targeted image understanding on the filtered subset

This keeps cost under control while still improving recall for diagrams, screenshots, architecture figures, and charts.

## Data Model Changes

### 1. Extend `rag_documents`

Add original and cleaned Markdown storage plus image processing summary fields.

New columns:

- `raw_markdown CLOB`
- `cleaned_markdown CLOB`
- `image_count INTEGER NOT NULL DEFAULT 0`
- `useful_image_count INTEGER NOT NULL DEFAULT 0`
- `image_processing_status VARCHAR(32) NOT NULL DEFAULT 'PENDING'`

Status values:

- `PENDING`
- `COMPLETED`
- `PARTIAL`
- `FAILED`
- `SKIPPED`

Rationale:

- `raw_markdown` preserves the MinerU original
- `cleaned_markdown` preserves the chunking input after image cleanup/enrichment
- counts and status support reprocessing and debugging

### 2. New table `rag_document_images`

Store extracted image nodes and their understanding results.

Suggested schema:

```sql
CREATE TABLE IF NOT EXISTS rag_document_images (
    id VARCHAR(64) PRIMARY KEY,
    document_id VARCHAR(64) NOT NULL,
    image_index INTEGER NOT NULL,
    section_heading_path VARCHAR(1024) DEFAULT '' NOT NULL,
    section_title VARCHAR(512) DEFAULT '' NOT NULL,
    markdown_image_text CLOB NOT NULL,
    image_path VARCHAR(2048) NOT NULL,
    alt_text VARCHAR(1024) DEFAULT '' NOT NULL,
    surrounding_text CLOB DEFAULT '' NOT NULL,
    candidate_score DOUBLE PRECISION NOT NULL,
    selected BOOLEAN NOT NULL,
    image_type VARCHAR(64),
    ocr_text CLOB,
    image_summary CLOB,
    importance_reason VARCHAR(1024),
    processing_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_rag_document_images_document
        FOREIGN KEY (document_id)
        REFERENCES rag_documents (document_id)
        ON DELETE CASCADE,
    CONSTRAINT uq_rag_document_images_document_index
        UNIQUE (document_id, image_index)
);
```

Useful `processing_status` values:

- `PENDING`
- `FILTERED_OUT`
- `PROCESSED`
- `FAILED`
- `MISSING_RESOURCE`

### 3. Optional future extension on chunks

Do not add image-derived fields directly to chunk tables in phase 1.

Reason:

- chunk content already stores the merged final text
- image analysis detail belongs to `rag_document_images`
- avoids schema sprawl

## New Domain Objects

Add records/classes in `backend/src/main/java/com/example/hellorag/document`:

- `StoredDocumentImage`
- `MarkdownImageReference`
- `ImageSelectionResult`
- `ImageUnderstandingResult`
- `MarkdownEnrichmentResult`

Suggested responsibilities:

- `MarkdownImageReference`: parsed image node plus surrounding context
- `ImageSelectionResult`: output of rule engine
- `ImageUnderstandingResult`: OCR/caption result
- `MarkdownEnrichmentResult`: cleaned markdown + extracted image rows
- `StoredDocumentImage`: persistence model

## Pipeline Changes

### New ingestion flow

1. MinerU returns raw Markdown
2. persist raw Markdown in memory for this request
3. extract image references from raw Markdown
4. score each image reference using rule-based selector
5. process selected images through OCR/caption
6. build cleaned/enriched Markdown
7. run `MarkdownChunker.split(cleanedMarkdown)`
8. persist:
   - updated document row
   - image rows
   - parent chunks
   - child chunks
9. write child chunks to vector store

## Image Candidate Filtering Rules

Implement a lightweight scorer with additive rules.

Positive signals:

- heading contains terms like `架构`, `流程`, `部署`, `截图`, `示意图`, `时序`, `图`, `表`
- nearby text contains `如下图`, `见下图`, `如图所示`, `控制台`, `页面`, `报错`
- alt text is non-empty and meaningful
- file path hints at figure-like assets
- large surrounding section is technical, operational, or explanatory

Negative signals:

- path or alt text suggests `logo`, `icon`, `avatar`, `banner`, `qr`
- section is obviously decorative or cover-like
- repeated small asset references in the same section
- no surrounding semantics at all

Recommended output:

- `candidateScore` numeric
- `selected` boolean by threshold
- `importanceReason`

## Image Understanding Strategy

Phase 1 should only process selected images.

Supported categories:

- architecture diagrams
- flowcharts
- charts
- product screenshots
- console screenshots
- error screenshots

Per selected image, generate:

- `imageType`
- `ocrText`
- `imageSummary`

Recommended normalized summary format:

```text
[Image Insight]
Type: architecture-diagram
Summary: This diagram shows ...
OCR: Ingestion / Embedding / Milvus / Rerank / LLM
```

## How Image Results Merge Back Into Markdown

Use "nearby section attachment".

Rules:

1. remove low-value image markdown lines completely
2. replace selected image markdown with a compact normalized image insight block
3. insert the block immediately after the original image reference position
4. keep the surrounding section structure unchanged

Example transformation:

Input:

```md
系统总体架构如下图所示：

![](images/abc.jpg)
```

Output:

```md
系统总体架构如下图所示：

[Image Insight]
Type: architecture-diagram
Summary: 该图描述了接入、解析、向量检索、Rerank、回答生成的整体链路。
OCR: Upload / MinerU / Chunking / Milvus / Rerank / LLM
```

This keeps chunking simple because `MarkdownChunker` continues to work on plain text-like Markdown.

## Retrieval and Answering Impact

After enrichment:

- lexical retrieval can match OCR/caption terms
- vector retrieval can embed image-derived summaries
- RRF and rerank benefit from image text like normal text
- final prompt gets image knowledge through parent chunk context

No retrieval-layer architecture change is required in phase 1.

## API and UI Changes

### Backend API

Extend the document detail response so users can inspect image processing results.

Recommended additions to document detail endpoint:

- document-level image stats
- list of extracted images with:
  - path
  - selected
  - score
  - type
  - summary
  - OCR

### Frontend

Document chunk view should eventually show:

- original image markdown reference
- whether it was filtered out
- generated image summary

Phase 1 UI can be minimal:

- show image count and useful image count
- add a collapsible "image analysis" section in document detail

## Storage and Reprocessing Strategy

Support future reprocessing without rerunning MinerU.

Because raw Markdown is persisted, the system can later:

- re-run filtering rules
- swap OCR/caption models
- rebuild cleaned Markdown
- re-chunk and reindex documents

Recommended future command path:

- `DocumentReindexService` can be extended to rebuild chunks from stored `cleaned_markdown`
- a later admin endpoint can trigger "reprocess images for document"

## Error Handling

The pipeline should degrade gracefully.

Cases:

1. image extraction fails:
   - fall back to raw Markdown chunking
   - mark document `PARTIAL`

2. some image resources are missing:
   - mark those image rows `MISSING_RESOURCE`
   - continue processing others

3. OCR/caption fails:
   - mark image row `FAILED`
   - either remove image line or replace with `[Image omitted: processing failed]`

4. all selected image processing fails:
   - continue chunking with filtered markdown
   - mark document `PARTIAL`

## Configuration Additions

Add to `ApplicationProperties` and `application.yml`:

- `app.rag.images.enabled`
- `app.rag.images.selection-threshold`
- `app.rag.images.max-images-per-document`
- `app.rag.images.max-selected-per-document`
- `app.rag.images.remove-low-value-images`
- `app.rag.images.insert-image-summary`
- `app.rag.images.ocr-provider`
- `app.rag.images.caption-provider`

These make rollout safer and allow fallback to current behavior.

## Files To Modify

### Existing backend files

- `backend/src/main/resources/schema.sql`
- `backend/src/main/java/com/example/hellorag/config/ApplicationProperties.java`
- `backend/src/main/resources/application.yml`
- `backend/src/main/java/com/example/hellorag/document/DocumentIngestionService.java`
- `backend/src/main/java/com/example/hellorag/document/DocumentChunkRepository.java`
- `backend/src/main/java/com/example/hellorag/document/DocumentReindexService.java`
- `backend/src/main/java/com/example/hellorag/document/DocumentChunksResponse` or related document detail response classes

### New backend files

- `backend/src/main/java/com/example/hellorag/document/MarkdownImageExtractor.java`
- `backend/src/main/java/com/example/hellorag/document/MarkdownImageSelector.java`
- `backend/src/main/java/com/example/hellorag/document/DocumentImageUnderstandingService.java`
- `backend/src/main/java/com/example/hellorag/document/MarkdownImageEnricher.java`
- `backend/src/main/java/com/example/hellorag/document/StoredDocumentImage.java`
- `backend/src/main/java/com/example/hellorag/document/MarkdownImageReference.java`
- `backend/src/main/java/com/example/hellorag/document/ImageSelectionResult.java`
- `backend/src/main/java/com/example/hellorag/document/ImageUnderstandingResult.java`
- `backend/src/main/java/com/example/hellorag/document/MarkdownEnrichmentResult.java`

### Frontend files

- `frontend/src/types.ts`
- `frontend/src/api.ts`
- `frontend/src/App.tsx`
- `frontend/src/App.css`

## Phase Plan

### Phase 1

- persist raw/cleaned Markdown
- extract image references
- rule-based selection
- selected-image summary placeholders with optional OCR/caption hook
- enriched Markdown chunking
- basic image inspection UI

### Phase 2

- stronger screenshot/diagram classification
- richer image insight rendering
- document reprocessing UI / endpoint

## Recommended First Implementation Slice

For the first delivery, implement:

1. raw + cleaned Markdown persistence
2. `rag_document_images` table
3. image extraction
4. rule-based selection
5. placeholder enrichment block without full multimodal model dependency

Then add OCR/caption behind a service interface so the rest of the pipeline is already stable.

This keeps risk low and allows incremental rollout.
