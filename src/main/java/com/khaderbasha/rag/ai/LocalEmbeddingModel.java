package com.khaderbasha.rag.ai;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic, offline bag-of-words embedding: tokens are lightly stemmed,
 * hashed into a fixed number of dimensions and L2-normalised. It exists so the
 * whole RAG pipeline (ingest, retrieve, evaluate) runs with no API key and no
 * network; swap this bean for a provider EmbeddingModel in production.
 */
public class LocalEmbeddingModel implements EmbeddingModel {

    public static final int DIMENSIONS = 256;

    private static final Pattern TOKEN = Pattern.compile("[a-z0-9]+");

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "been", "but", "by", "can", "could", "did", "do", "does",
            "for", "from", "had", "has", "have", "how", "i", "if", "in", "into", "is", "it", "its", "may", "my",
            "no", "not", "of", "on", "or", "our", "should", "so", "than", "that", "the", "their", "them", "then",
            "there", "these", "they", "this", "those", "to", "us", "was", "we", "were", "what", "when", "where",
            "which", "who", "why", "will", "with", "would", "you", "your");

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> embeddings = new ArrayList<>();
        List<String> inputs = request.getInstructions();
        for (int i = 0; i < inputs.size(); i++) {
            embeddings.add(new Embedding(embedText(inputs.get(i)), i));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embedText(document.getText());
    }

    @Override
    public float[] embed(String text) {
        return embedText(text);
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    float[] embedText(String text) {
        float[] vector = new float[DIMENSIONS];
        for (String token : tokens(text)) {
            int index = Math.floorMod(token.hashCode(), DIMENSIONS);
            vector[index] += 1.0f;
        }
        double norm = 0.0;
        for (float value : vector) {
            norm += value * value;
        }
        norm = Math.sqrt(norm);
        if (norm > 0.0) {
            for (int i = 0; i < vector.length; i++) {
                vector[i] = (float) (vector[i] / norm);
            }
        }
        return vector;
    }

    /** Lowercase, tokenise, drop stop words and apply a deliberately small stemmer. */
    public static List<String> tokens(String text) {
        List<String> tokens = new ArrayList<>();
        if (text == null) {
            return tokens;
        }
        Matcher matcher = TOKEN.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String token = matcher.group();
            boolean singleDigit = token.length() == 1 && Character.isDigit(token.charAt(0));
            if (STOP_WORDS.contains(token) || (token.length() < 2 && !singleDigit)) {
                continue;
            }
            tokens.add(stem(token));
        }
        return tokens;
    }

    static String stem(String token) {
        if (token.endsWith("ies") && token.length() > 4) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.endsWith("ing") && token.length() > 5) {
            return token.substring(0, token.length() - 3);
        }
        if (token.endsWith("ed") && token.length() > 4) {
            return token.substring(0, token.length() - 2);
        }
        if (token.endsWith("s") && !token.endsWith("ss") && token.length() > 3) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }
}
