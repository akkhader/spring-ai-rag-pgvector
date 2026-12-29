package com.khaderbasha.rag.eval;

public record EvalCase(
        String id,
        String question,
        String expectedDocId,
        String expectedKeyword,
        boolean answerable) {
}
