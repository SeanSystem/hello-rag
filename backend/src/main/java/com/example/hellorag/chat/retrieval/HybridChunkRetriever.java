package com.example.hellorag.chat.retrieval;

import com.example.hellorag.chat.rerank.RerankService;
import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

@Service
public class HybridChunkRetriever {

    private static final Logger log = LoggerFactory.getLogger(HybridChunkRetriever.class);

    private final VectorStore vectorStore;
    private final LexicalChunkSearchService lexicalChunkSearchService;
    private final RerankService rerankService;
    private final ApplicationProperties properties;

    public HybridChunkRetriever(
            VectorStore vectorStore,
            LexicalChunkSearchService lexicalChunkSearchService,
            RerankService rerankService,
            ApplicationProperties properties
    ) {
        this.vectorStore = vectorStore;
        this.lexicalChunkSearchService = lexicalChunkSearchService;
        this.rerankService = rerankService;
        this.properties = properties;
    }

    public List<Document> retrieve(String query) {
        return retrieve(null, query);
    }

    public List<Document> retrieve(String sessionId, String query) {
        long retrievalStart = System.currentTimeMillis();
        String traceId = sessionId == null || sessionId.isBlank() ? "standalone" : sessionId;

        long vectorStart = System.currentTimeMillis();
        List<Document> vectorMatches = vectorStore.similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(properties.hybrid().vectorCandidateCount())
                .build());
        log.info("Vector retrieval completed sessionId={} candidates={} elapsedMs={}",
                traceId,
                vectorMatches.size(),
                System.currentTimeMillis() - vectorStart);

        long lexicalStart = System.currentTimeMillis();
        List<Document> lexicalMatches = lexicalChunkSearchService.search(query, properties.hybrid().lexicalCandidateCount()).stream()
                .map(this::toDocument)
                .toList();
        log.info("Lexical retrieval completed sessionId={} candidates={} elapsedMs={}",
                traceId,
                lexicalMatches.size(),
                System.currentTimeMillis() - lexicalStart);

        Map<String, Candidate> candidates = new LinkedHashMap<>();
        applyRrf(candidates, vectorMatches);
        applyRrf(candidates, lexicalMatches);

        List<Document> fusedMatches = candidates.values().stream()
                .sorted(Comparator.comparingDouble(Candidate::score).reversed())
                .map(candidate -> withScore(candidate.document(), candidate.score()))
                .toList();
        log.info("RRF fusion completed sessionId={} fusedCandidates={} vectorCandidates={} lexicalCandidates={}",
                traceId,
                fusedMatches.size(),
                vectorMatches.size(),
                lexicalMatches.size());

        int rerankCandidateCount = Math.min(properties.rerank().candidateCount(), fusedMatches.size());
        List<Document> rerankCandidates = fusedMatches.subList(0, rerankCandidateCount);
        long rerankStart = System.currentTimeMillis();
        List<Document> finalMatches = rerankService.rerank(query, rerankCandidates, rerankCandidateCount);
        log.info("Rerank completed sessionId={} inputCandidates={} outputCandidates={} elapsedMs={}",
                traceId,
                rerankCandidates.size(),
                finalMatches.size(),
                System.currentTimeMillis() - rerankStart);

        List<Document> topMatches = finalMatches.stream()
                .limit(properties.topK())
                .toList();
        log.info("Hybrid retrieval completed sessionId={} finalMatches={} elapsedMs={}",
                traceId,
                topMatches.size(),
                System.currentTimeMillis() - retrievalStart);
        return topMatches;
    }

    private void applyRrf(Map<String, Candidate> candidates, List<Document> rankedMatches) {
        int rrfK = properties.hybrid().rrfK();
        for (int i = 0; i < rankedMatches.size(); i++) {
            Document document = rankedMatches.get(i);
            String chunkId = metadataText(document, "chunkId");
            if (chunkId.isBlank()) {
                continue;
            }
            double contribution = 1d / (rrfK + i + 1d);
            Candidate existing = candidates.get(chunkId);
            if (existing == null) {
                candidates.put(chunkId, new Candidate(document, contribution));
            } else {
                candidates.put(chunkId, new Candidate(existing.document(), existing.score() + contribution));
            }
        }
    }

    private Document toDocument(LexicalChunkSearchService.ScoredChunk scoredChunk) {
        StoredDocumentChunk chunk = scoredChunk.chunk();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("documentId", chunk.documentId());
        metadata.put("parentId", chunk.parentId());
        metadata.put("chunkId", chunk.id());
        metadata.put("chunkIndex", chunk.chunkIndex());
        metadata.put("childIndex", chunk.childIndex());
        metadata.put("title", chunk.title());
        metadata.put("headingPath", chunk.headingPath());
        metadata.put("score", scoredChunk.score());
        metadata.put("retrievalMethod", "lexical");
        metadata = sanitizeMetadata(metadata);
        return new Document(chunk.content(), metadata);
    }

    private Document withScore(Document document, double score) {
        Map<String, Object> metadata = sanitizeMetadata(document.getMetadata());
        metadata.put("score", score);
        return new Document(document.getText(), metadata);
    }

    private Map<String, Object> sanitizeMetadata(Map<String, Object> metadata) {
        Map<String, Object> sanitized = new HashMap<>();
        for (Map.Entry<String, Object> entry : metadata.entrySet()) {
            if (Objects.nonNull(entry.getValue())) {
                sanitized.put(entry.getKey(), entry.getValue());
            }
        }
        return sanitized;
    }

    private String metadataText(Document document, String key) {
        Object value = document.getMetadata().get(key);
        return value == null ? "" : value.toString();
    }

    private record Candidate(Document document, double score) {
    }
}
