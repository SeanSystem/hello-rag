package com.example.hellorag.document.api;

import com.example.hellorag.document.api.DocumentController;
import com.example.hellorag.document.api.ReindexResponse;
import com.example.hellorag.document.application.DocumentIngestionService;
import com.example.hellorag.document.application.DocumentReindexService;
import com.example.hellorag.document.domain.StoredDocument;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.domain.StoredParentDocumentChunk;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DocumentIngestionService ingestionService;

    @MockitoBean
    private DocumentChunkRepository repository;

    @MockitoBean
    private DocumentReindexService reindexService;

    @Test
    void listsUploadedDocuments() throws Exception {
        when(repository.findAllDocuments()).thenReturn(List.of(new StoredDocument(
                "doc-1",
                "guide.pdf",
                "guide.md",
                "task-1",
                "https://cdn.example/full.md",
                "# raw",
                "# cleaned",
                2,
                0,
                0,
                "SKIPPED",
                Instant.parse("2026-06-18T09:00:00Z")
        )));

        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].documentId").value("doc-1"))
                .andExpect(jsonPath("$[0].filename").value("guide.pdf"))
                .andExpect(jsonPath("$[0].chunkCount").value(2));
    }

    @Test
    void returnsChunksForDocument() throws Exception {
        when(repository.findDocumentById("doc-1")).thenReturn(Optional.of(new StoredDocument(
                "doc-1",
                "guide.pdf",
                "guide.md",
                "task-1",
                "https://cdn.example/full.md",
                "# raw",
                "# cleaned",
                2,
                0,
                0,
                "SKIPPED",
                Instant.parse("2026-06-18T09:00:00Z")
        )));
        when(repository.findParentChunksByDocumentId("doc-1")).thenReturn(List.of(
                new StoredParentDocumentChunk("parent-1", "doc-1", 0, "Guide", "Guide", "# Guide", 7, 1),
                new StoredParentDocumentChunk("parent-2", "doc-1", 1, "Guide > Usage", "Usage", "## Usage", 8, 1)
        ));
        when(repository.findChunksByDocumentId("doc-1")).thenReturn(List.of(
                new StoredDocumentChunk("chunk-1", "doc-1", "parent-1", 0, 0, "Guide", "Guide", "# Guide", 7, null, null),
                new StoredDocumentChunk("chunk-2", "doc-1", "parent-2", 1, 0, "Guide > Usage", "Usage", "## Usage", 8, null, null)
        ));
        when(repository.findImagesByDocumentId("doc-1")).thenReturn(List.of());

        mockMvc.perform(get("/api/documents/doc-1/chunks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.document.documentId").value("doc-1"))
                .andExpect(jsonPath("$.parents", hasSize(2)))
                .andExpect(jsonPath("$.parents[0].id").value("parent-1"))
                .andExpect(jsonPath("$.chunks", hasSize(2)))
                .andExpect(jsonPath("$.images", hasSize(0)))
                .andExpect(jsonPath("$.chunks[0].id").value("chunk-1"))
                .andExpect(jsonPath("$.chunks[0].parentId").value("parent-1"))
                .andExpect(jsonPath("$.chunks[0].chunkIndex").value(0))
                .andExpect(jsonPath("$.chunks[0].content").value("# Guide"));
    }

    @Test
    void returnsNotFoundForMissingDocumentChunks() throws Exception {
        when(repository.findDocumentById("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/documents/missing/chunks"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rebuildsVectorIndex() throws Exception {
        when(reindexService.reindexAll()).thenReturn(new ReindexResponse(2, 20));

        mockMvc.perform(post("/api/documents/reindex"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents").value(2))
                .andExpect(jsonPath("$.chunks").value(20));
    }
}
