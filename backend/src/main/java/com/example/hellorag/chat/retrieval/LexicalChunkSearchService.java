package com.example.hellorag.chat.retrieval;

import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class LexicalChunkSearchService {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("[\\p{IsHan}]+|[\\p{Alnum}_./:-]+");
    private static final double BM25_K1 = 1.5d;
    private static final double BM25_B = 0.75d;

    private final DocumentChunkRepository documentChunkRepository;

    public LexicalChunkSearchService(DocumentChunkRepository documentChunkRepository) {
        this.documentChunkRepository = documentChunkRepository;
    }

    public List<ScoredChunk> search(String query, int limit) {
        if (query == null || query.isBlank() || limit <= 0) {
            return List.of();
        }

        List<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) {
            return List.of();
        }

        List<StoredDocumentChunk> chunks = documentChunkRepository.findAllChunks();
        if (chunks.isEmpty()) {
            return List.of();
        }

        List<ChunkTermStats> stats = new ArrayList<>(chunks.size());
        Map<String, Integer> documentFrequency = new HashMap<>();
        double totalLength = 0d;
        for (StoredDocumentChunk chunk : chunks) {
            List<String> tokens = tokenize(chunk.title() + "\n" + chunk.headingPath() + "\n" + chunk.content());
            ChunkTermStats chunkStats = new ChunkTermStats(chunk, termFrequency(tokens), tokens.size());
            stats.add(chunkStats);
            totalLength += chunkStats.length();

            Set<String> uniqueTokens = new HashSet<>(chunkStats.termFrequency().keySet());
            for (String token : uniqueTokens) {
                documentFrequency.merge(token, 1, Integer::sum);
            }
        }

        double averageLength = totalLength / stats.size();
        List<ScoredChunk> scored = stats.stream()
                .map(chunkStats -> new ScoredChunk(chunkStats.chunk(), scoreChunk(chunkStats, queryTokens, documentFrequency, stats.size(), averageLength)))
                .filter(result -> result.score() > 0d)
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(limit)
                .toList();

        return scored;
    }

    private double scoreChunk(
            ChunkTermStats chunkStats,
            List<String> queryTokens,
            Map<String, Integer> documentFrequency,
            int documentCount,
            double averageLength
    ) {
        double score = 0d;
        Map<String, Integer> queryFrequency = termFrequency(queryTokens);
        for (Map.Entry<String, Integer> entry : queryFrequency.entrySet()) {
            String token = entry.getKey();
            Integer termFrequency = chunkStats.termFrequency().get(token);
            if (termFrequency == null || termFrequency == 0) {
                continue;
            }

            int df = documentFrequency.getOrDefault(token, 0);
            double idf = Math.log(1d + (documentCount - df + 0.5d) / (df + 0.5d));
            double numerator = termFrequency * (BM25_K1 + 1d);
            double denominator = termFrequency + BM25_K1 * (1d - BM25_B + BM25_B * chunkStats.length() / Math.max(averageLength, 1d));
            score += idf * (numerator / denominator) * entry.getValue();
        }
        return score;
    }

    private Map<String, Integer> termFrequency(List<String> tokens) {
        Map<String, Integer> frequencies = new HashMap<>();
        for (String token : tokens) {
            frequencies.merge(token, 1, Integer::sum);
        }
        return frequencies;
    }

    private List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String token = matcher.group();
            if (isHan(token)) {
                tokens.add(token);
                for (int i = 0; i < token.length() - 1; i++) {
                    tokens.add(token.substring(i, i + 2));
                }
            } else {
                tokens.add(token);
            }
        }
        return tokens;
    }

    private boolean isHan(String token) {
        return token.codePoints().allMatch(codePoint -> Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN);
    }

    public record ScoredChunk(StoredDocumentChunk chunk, double score) {
    }

    private record ChunkTermStats(
            StoredDocumentChunk chunk,
            Map<String, Integer> termFrequency,
            int length
    ) {
    }
}
