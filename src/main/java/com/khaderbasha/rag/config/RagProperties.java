package com.khaderbasha.rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rag")
public class RagProperties {

    /** Number of chunks the retriever asks the vector store for. */
    private int topK = 4;

    /** Minimum cosine similarity for a chunk to be considered relevant. */
    private double similarityThreshold = 0.2;

    /** Ingest the bundled knowledge base as soon as the application is ready. */
    private boolean ingestOnStartup = true;

    private String tableName = "rag_documents";

    private Eval eval = new Eval();

    public int getTopK() {
        return topK;
    }

    public void setTopK(int topK) {
        this.topK = topK;
    }

    public double getSimilarityThreshold() {
        return similarityThreshold;
    }

    public void setSimilarityThreshold(double similarityThreshold) {
        this.similarityThreshold = similarityThreshold;
    }

    public boolean isIngestOnStartup() {
        return ingestOnStartup;
    }

    public void setIngestOnStartup(boolean ingestOnStartup) {
        this.ingestOnStartup = ingestOnStartup;
    }

    public String getTableName() {
        return tableName;
    }

    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    public Eval getEval() {
        return eval;
    }

    public void setEval(Eval eval) {
        this.eval = eval;
    }

    public static class Eval {
        private double minRetrievalHitRate = 0.8;
        private double minKeywordAccuracy = 0.8;
        private double minRefusalAccuracy = 1.0;

        public double getMinRetrievalHitRate() {
            return minRetrievalHitRate;
        }

        public void setMinRetrievalHitRate(double minRetrievalHitRate) {
            this.minRetrievalHitRate = minRetrievalHitRate;
        }

        public double getMinKeywordAccuracy() {
            return minKeywordAccuracy;
        }

        public void setMinKeywordAccuracy(double minKeywordAccuracy) {
            this.minKeywordAccuracy = minKeywordAccuracy;
        }

        public double getMinRefusalAccuracy() {
            return minRefusalAccuracy;
        }

        public void setMinRefusalAccuracy(double minRefusalAccuracy) {
            this.minRefusalAccuracy = minRefusalAccuracy;
        }
    }
}
