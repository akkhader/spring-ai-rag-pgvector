package com.khaderbasha.rag.ai;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExtractiveChatModelTest {

    private final ExtractiveChatModel model = new ExtractiveChatModel();

    @Test
    void answersFromContextUsingTheMostRelevantSentence() {
        String context = """
                Context information is below.
                ---------------------
                Standard domestic orders are delivered in 2 to 4 business days after pickup.
                The most common missing document for cross-border orders is a commercial invoice.
                Perishable food can be shipped only with prior approval.
                ---------------------
                Given the context information and no prior knowledge, answer the query.
                Query: Which document is missing for a cross-border customs hold?
                Answer:""";
        ChatResponse response = model.call(new Prompt(List.of(
                new SystemMessage("You are a shipping-policy assistant."),
                new UserMessage(context))));

        String answer = response.getResult().getOutput().getText();
        assertThat(answer).contains("commercial invoice");
        assertThat(response.getMetadata().getModel()).isEqualTo(ExtractiveChatModel.MODEL_ID);
        assertThat(response.getMetadata().getUsage().getPromptTokens()).isPositive();
        assertThat(response.getMetadata().getUsage().getCompletionTokens()).isPositive();
        assertThat(response.getMetadata().getUsage().getTotalTokens())
                .isEqualTo(response.getMetadata().getUsage().getPromptTokens()
                        + response.getMetadata().getUsage().getCompletionTokens());
    }

    @Test
    void refusesWhenNothingInContextMatchesTheQuestion() {
        String context = """
                Context information is below.
                ---------------------
                Perishable food can be shipped only with prior approval.
                Claims are resolved within 7 business days.
                ---------------------
                Given the context information and no prior knowledge, answer the query.
                Query: What is the CEO's name?
                Answer:""";
        ChatResponse response = model.call(new Prompt(List.of(new UserMessage(context))));

        assertThat(response.getResult().getOutput().getText()).isEqualTo(ExtractiveChatModel.REFUSAL);
    }
}
