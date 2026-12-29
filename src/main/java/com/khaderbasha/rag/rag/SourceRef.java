package com.khaderbasha.rag.rag;

public record SourceRef(
        String docId,
        String title,
        String snippet,
        Double score) {
}
