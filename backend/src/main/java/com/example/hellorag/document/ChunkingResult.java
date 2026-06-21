package com.example.hellorag.document;

import java.util.List;

public record ChunkingResult(
        List<ParentChunkDraft> parents,
        List<ChildChunkDraft> children
) {
}
