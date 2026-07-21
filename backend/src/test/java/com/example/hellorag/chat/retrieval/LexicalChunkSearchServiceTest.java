package com.example.hellorag.chat.retrieval;

import com.example.hellorag.chat.retrieval.LexicalChunkSearchService;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LexicalChunkSearchServiceTest {

    @Test
    void ranksKeywordHeavyChunkAboveGenericContent() {
        DocumentChunkRepository repository = mock(DocumentChunkRepository.class);
        when(repository.findAllChunks()).thenReturn(List.of(
                new StoredDocumentChunk(
                        "chunk-1",
                        "doc-1",
                        "parent-1",
                        0,
                        0,
                        "Guide > Networking",
                        "Networking",
                        "Troubleshooting ERR_CONN_RESET timeout while connecting to gateway.",
                        68,
                        null,
                        null
                ),
                new StoredDocumentChunk(
                        "chunk-2",
                        "doc-1",
                        "parent-2",
                        1,
                        0,
                        "Guide > Intro",
                        "Intro",
                        "This guide introduces the product and basic concepts.",
                        55,
                        null,
                        null
                )
        ));

        LexicalChunkSearchService service = new LexicalChunkSearchService(repository);

        List<LexicalChunkSearchService.ScoredChunk> results = service.search("ERR_CONN_RESET timeout", 2);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).chunk().id()).isEqualTo("chunk-1");
        assertThat(results.get(0).score()).isPositive();
    }
}
