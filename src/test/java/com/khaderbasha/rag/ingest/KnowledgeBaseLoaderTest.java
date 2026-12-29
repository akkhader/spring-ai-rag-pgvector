package com.khaderbasha.rag.ingest;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeBaseLoaderTest {

    private final KnowledgeBaseLoader loader = new KnowledgeBaseLoader();

    @Test
    void loadsEveryBundledDocument() {
        List<Document> chunks = loader.load();

        assertThat(chunks).isNotEmpty();
        Set<String> docIds = chunks.stream()
                .map(document -> String.valueOf(document.getMetadata().get("docId")))
                .collect(Collectors.toSet());
        assertThat(docIds).containsExactlyInAnyOrder(
                "delivery-timelines", "customs-holds", "failed-delivery", "address-changes",
                "damaged-or-lost", "refunds-and-cod", "restricted-items");
    }

    @Test
    void everyChunkHasStableIdAndMetadata() {
        List<Document> chunks = loader.load();

        for (Document chunk : chunks) {
            assertThat(chunk.getId()).matches("[a-z-]+#\\d+");
            assertThat(chunk.getMetadata()).containsKeys("docId", "title", "chunk");
            assertThat(chunk.getText()).isNotBlank();
            assertThat(chunk.getText()).doesNotStartWith("#");
        }
    }

    @Test
    void isDeterministicAcrossCalls() {
        List<String> first = loader.load().stream().map(Document::getId).toList();
        List<String> second = loader.load().stream().map(Document::getId).toList();

        assertThat(first).isEqualTo(second).contains("customs-holds#0");
    }
}
