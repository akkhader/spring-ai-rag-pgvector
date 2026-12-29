package com.khaderbasha.rag.rag;

import java.util.List;

public record AnswerResponse(
        String answer,
        List<SourceRef> sources,
        String model,
        int promptTokens,
        int completionTokens,
        int totalTokens) {
}
