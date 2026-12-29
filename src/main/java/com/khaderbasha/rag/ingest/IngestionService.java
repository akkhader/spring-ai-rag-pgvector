package com.khaderbasha.rag.ingest;

import com.khaderbasha.rag.config.RagProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final KnowledgeBaseLoader loader;
    private final VectorStore vectorStore;
    private final RagProperties properties;
    private final AtomicBoolean ingested = new AtomicBoolean(false);

    public IngestionService(KnowledgeBaseLoader loader, VectorStore vectorStore, RagProperties properties) {
        this.loader = loader;
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ingestOnStartup() {
        if (properties.isIngestOnStartup()) {
            ingest();
        }
    }

    /**
     * Chunks are written with deterministic ids (docId#n), so running ingestion
     * again overwrites the same rows instead of duplicating them.
     */
    public synchronized IngestResult ingest() {
        List<Document> documents = loader.load();
        if (!documents.isEmpty()) {
            vectorStore.add(documents);
        }
        ingested.set(true);
        long docCount = documents.stream()
                .map(document -> String.valueOf(document.getMetadata().get("docId")))
                .distinct()
                .count();
        log.info("Ingested {} chunks from {} documents into the vector store", documents.size(), docCount);
        return new IngestResult(documents.size(), (int) docCount);
    }

    public boolean isIngested() {
        return ingested.get();
    }

    public record IngestResult(int chunks, int documents) {
    }
}
