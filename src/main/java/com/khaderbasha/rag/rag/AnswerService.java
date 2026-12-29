package com.khaderbasha.rag.rag;

import com.khaderbasha.rag.config.RagProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class AnswerService {

    private static final int MIN_QUESTION_CHARS = 5;
    private static final int MAX_QUESTION_CHARS = 500;
    private static final int SNIPPET_CHARS = 180;

    private final ChatClient chatClient;
    private final VectorStore vectorStore;
    private final RagProperties properties;

    public AnswerService(ChatClient chatClient, VectorStore vectorStore, RagProperties properties) {
        this.chatClient = chatClient;
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    public AnswerResponse answer(String rawQuestion) {
        String question = validate(rawQuestion);

        ChatClientResponse clientResponse = chatClient.prompt()
                .user(question)
                .call()
                .chatClientResponse();

        ChatResponse chatResponse = clientResponse.chatResponse();
        String answer = chatResponse.getResult().getOutput().getText();
        List<SourceRef> sources = documents(clientResponse, question).stream()
                .map(AnswerService::toSource)
                .toList();

        Usage usage = chatResponse.getMetadata().getUsage();
        return new AnswerResponse(
                answer,
                sources,
                chatResponse.getMetadata().getModel(),
                intValue(usage.getPromptTokens()),
                intValue(usage.getCompletionTokens()),
                intValue(usage.getTotalTokens()));
    }

    private static String validate(String rawQuestion) {
        if (rawQuestion == null || rawQuestion.isBlank()) {
            throw new IllegalArgumentException("question is required");
        }
        String question = rawQuestion.trim();
        if (question.length() < MIN_QUESTION_CHARS || question.length() > MAX_QUESTION_CHARS) {
            throw new IllegalArgumentException(
                    "question must be between " + MIN_QUESTION_CHARS + " and " + MAX_QUESTION_CHARS + " characters");
        }
        return question;
    }

    @SuppressWarnings("unchecked")
    private List<Document> documents(ChatClientResponse clientResponse, String question) {
        Object retrieved = clientResponse.context() == null
                ? null
                : clientResponse.context().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
        if (retrieved instanceof List<?> list) {
            List<Document> documents = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Document document) {
                    documents.add(document);
                }
            }
            return documents;
        }
        // Fallback: if the advisor did not expose its context, repeat the same search for citations.
        return vectorStore.similaritySearch(SearchRequest.builder()
                .query(question)
                .topK(properties.getTopK())
                .similarityThreshold(properties.getSimilarityThreshold())
                .build());
    }

    private static SourceRef toSource(Document document) {
        String text = document.getText() == null ? "" : document.getText();
        String snippet = text.length() <= SNIPPET_CHARS ? text : text.substring(0, SNIPPET_CHARS) + "...";
        return new SourceRef(
                String.valueOf(document.getMetadata().get("docId")),
                String.valueOf(document.getMetadata().get("title")),
                snippet,
                document.getScore());
    }

    private static int intValue(Integer value) {
        return value == null ? 0 : value;
    }
}
