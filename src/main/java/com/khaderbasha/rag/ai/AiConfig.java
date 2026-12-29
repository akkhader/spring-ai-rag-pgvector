package com.khaderbasha.rag.ai;

import com.khaderbasha.rag.config.RagProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    /**
     * Offline stand-ins. In production replace these two beans with a provider
     * starter (for example Ollama or OpenAI) - the rest of the pipeline works
     * against the Spring AI interfaces unchanged.
     */
    @Bean
    public EmbeddingModel embeddingModel() {
        return new LocalEmbeddingModel();
    }

    @Bean
    public ChatModel chatModel() {
        return new ExtractiveChatModel();
    }

    @Bean
    public ChatClient chatClient(ChatModel chatModel, VectorStore vectorStore, RagProperties properties) {
        QuestionAnswerAdvisor answerAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(SearchRequest.builder()
                        .topK(properties.getTopK())
                        .similarityThreshold(properties.getSimilarityThreshold())
                        .build())
                .build();

        return ChatClient.builder(chatModel)
                .defaultSystem("You are a shipping-policy assistant. Answer only from the supplied context. "
                        + "If the context does not contain the answer, say you do not have enough information.")
                .defaultAdvisors(answerAdvisor)
                .build();
    }
}
