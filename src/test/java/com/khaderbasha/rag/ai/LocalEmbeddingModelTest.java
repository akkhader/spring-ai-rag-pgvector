package com.khaderbasha.rag.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LocalEmbeddingModelTest {

    private final LocalEmbeddingModel model = new LocalEmbeddingModel();

    @Test
    void producesFixedDimensionUnitVectors() {
        float[] vector = model.embed("customs hold commercial invoice");

        assertThat(vector).hasSize(LocalEmbeddingModel.DIMENSIONS);
        double norm = 0.0;
        for (float value : vector) {
            norm += value * value;
        }
        assertThat(Math.sqrt(norm)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-4));
        assertThat(model.dimensions()).isEqualTo(LocalEmbeddingModel.DIMENSIONS);
    }

    @Test
    void isDeterministic() {
        assertThat(model.embed("failed delivery re-attempt")).isEqualTo(model.embed("failed delivery re-attempt"));
    }

    @Test
    void relatedTextIsCloserThanUnrelatedText() {
        float[] query = model.embed("Which document is missing for a customs hold?");
        float[] customs = model.embed("The most common missing document for cross-border orders is a commercial invoice.");
        float[] batteries = model.embed("Batteries, flammable liquids and perfumes are not allowed.");

        assertThat(cosine(query, customs)).isGreaterThan(cosine(query, batteries));
        assertThat(cosine(query, customs)).isGreaterThan(0.2);
    }

    @Test
    void emptyInputProducesZeroVector() {
        float[] vector = model.embed("   ");
        assertThat(vector).hasSize(LocalEmbeddingModel.DIMENSIONS);
        for (float value : vector) {
            assertThat(value).isZero();
        }
    }

    @Test
    void stemsPluralsAndPastTense() {
        assertThat(LocalEmbeddingModel.tokens("parcels delivered within 7 calendar days"))
                .contains("parcel", "deliver", "7", "calendar", "day");
        assertThat(LocalEmbeddingModel.tokens("What is the weather today?")).doesNotContain("what", "is", "the");
    }

    private static double cosine(float[] left, float[] right) {
        double dot = 0.0;
        for (int i = 0; i < left.length; i++) {
            dot += left[i] * right[i];
        }
        return dot;
    }
}
