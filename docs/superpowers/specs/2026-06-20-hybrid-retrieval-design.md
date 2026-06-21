# Hybrid Retrieval Design

**Date:** 2026-06-20

**Goal**

Upgrade chat retrieval from vector-only search to hybrid retrieval using BM25-style lexical search over child chunks, vector search over Milvus, and Reciprocal Rank Fusion (RRF) for ranking.

**Chosen Approach**

Use an application-local lexical retriever backed by persisted child chunks in `rag_document_chunks`. Keep vector retrieval unchanged. Run both retrievers per question, fuse their ranked results with RRF, and then reuse the existing parent-chunk aggregation flow.

**Why This Approach**

- No new infrastructure is required.
- RRF avoids score normalization issues between BM25 and vector similarity.
- It fits the current parent-child chunking model cleanly.
- It gives a fast path to validate retrieval quality before adding rerank or external search infra.

**Scope**

- Add lexical retrieval over stored child chunks.
- Add RRF fusion for vector and lexical candidate lists.
- Keep parent-context assembly and answer generation unchanged after fusion.
- Add configuration for lexical candidate count and RRF constant.

**Out of Scope**

- External search engines such as Elasticsearch/OpenSearch.
- Learned reranking.
- Document-type-specific retrieval strategies.

**Design Summary**

1. `VectorStore` continues to return child chunk matches.
2. A new lexical retriever loads child chunks from the repository, tokenizes query/content, computes BM25-style scores, and returns ranked child chunk matches.
3. A hybrid retriever merges both ranked lists by `chunkId` using RRF.
4. The fused child chunk list is passed into the existing parent aggregation flow.
5. Source snippets continue to point to child chunks while prompt context is built from parents.

**Testing**

- Verify lexical retrieval can surface keyword-heavy chunks.
- Verify RRF promotes chunks that appear in both lexical and vector results.
- Verify parent aggregation still deduplicates multiple child hits under the same parent.
