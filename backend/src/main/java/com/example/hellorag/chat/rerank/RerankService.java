package com.example.hellorag.chat.rerank;

import java.util.List;
import org.springframework.ai.document.Document;

public interface RerankService {

    List<Document> rerank(String query, List<Document> candidates, int topN);
}
