package com.khaderbasha.rag.ai;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline extractive answerer used in place of a hosted LLM. It reads the
 * prompt the RAG advisor assembled (context + question), scores every context
 * sentence by token overlap with the question and returns the best one or two.
 * If nothing overlaps it refuses — the same "answer only from context"
 * behaviour a production model is instructed to follow.
 */
public class ExtractiveChatModel implements ChatModel {

    public static final String MODEL_ID = "local-extractive-v1";
    public static final String REFUSAL = "I don't have enough information in the shipping policy documents to answer that.";

    private static final Pattern SENTENCE_BREAK = Pattern.compile("(?<=[.!?])\\s+|\\R+");
    private static final Pattern QUERY_BLOCK = Pattern.compile("(?is)Query:\\s*(.+?)(?:\\R\\s*Answer:|$)");
    private static final List<String> BOILERPLATE = List.of(
            "context information", "prior knowledge", "answer the query", "follow the following rules",
            "given the context", "---------------------", "here is the context",
            "reply to the user comment", "can't answer the question", "provided history information");

    @Override
    public ChatResponse call(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();
        StringBuilder fullText = new StringBuilder();
        for (Message message : messages) {
            if (message.getText() != null && !message.getText().isBlank()) {
                fullText.append(message.getText()).append('\n');
            }
        }
        String full = fullText.toString().trim();
        String question = extractQuestion(messages, full);
        Set<String> questionTokens = new LinkedHashSet<>(LocalEmbeddingModel.tokens(question));

        List<ScoredSentence> scored = new ArrayList<>();
        int order = 0;
        for (Message message : messages) {
            if (message.getMessageType() == MessageType.SYSTEM || message.getText() == null) {
                continue;
            }
            for (String raw : SENTENCE_BREAK.split(message.getText())) {
                String sentence = raw.trim();
                if (sentence.length() < 20 || sentence.endsWith("?")) {
                    continue;
                }
                String lower = sentence.toLowerCase(Locale.ROOT);
                if (isBoilerplate(lower)) {
                    continue;
                }
                int score = 0;
                for (String token : LocalEmbeddingModel.tokens(sentence)) {
                    if (questionTokens.contains(token)) {
                        score++;
                    }
                }
                if (score > 0) {
                    scored.add(new ScoredSentence(sentence, score, order++));
                }
            }
        }

        scored.sort((left, right) -> left.score != right.score
                ? Integer.compare(right.score, left.score)
                : Integer.compare(left.order, right.order));

        String answer = scored.isEmpty() ? REFUSAL : compose(scored);

        int promptTokens = Math.max(1, full.length() / 4);
        int completionTokens = Math.max(1, answer.length() / 4);
        ChatResponseMetadata metadata = ChatResponseMetadata.builder()
                .model(MODEL_ID)
                .usage(new DefaultUsage(promptTokens, completionTokens, promptTokens + completionTokens))
                .build();
        return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))), metadata);
    }

    private static boolean isBoilerplate(String lower) {
        for (String marker : BOILERPLATE) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return lower.startsWith("query:");
    }

    private static String extractQuestion(List<Message> messages, String full) {
        // The QuestionAnswerAdvisor prompt starts with the user question, then the context block.
        for (int i = messages.size() - 1; i >= 0; i--) {
            Message message = messages.get(i);
            if (message.getMessageType() != MessageType.SYSTEM && message.getText() != null) {
                String text = message.getText();
                int marker = text.indexOf("Context information is below");
                if (marker > 0) {
                    return text.substring(0, marker).trim();
                }
            }
        }
        Matcher matcher = QUERY_BLOCK.matcher(full);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        for (int i = messages.size() - 1; i >= 0; i--) {
            Message message = messages.get(i);
            if (message.getMessageType() != MessageType.SYSTEM && message.getText() != null) {
                return message.getText().trim();
            }
        }
        return full;
    }

    private static String compose(List<ScoredSentence> scored) {
        int topScore = scored.get(0).score;
        StringBuilder answer = new StringBuilder();
        int taken = 0;
        for (ScoredSentence candidate : scored) {
            if (taken >= 3) {
                break;
            }
            if (taken > 0 && candidate.score < Math.max(1, topScore - 1)) {
                break;
            }
            if (answer.length() > 0) {
                answer.append(' ');
            }
            answer.append(candidate.sentence);
            taken++;
        }
        return answer.toString();
    }

    private record ScoredSentence(String sentence, int score, int order) {
    }
}
