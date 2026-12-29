package com.khaderbasha.rag.eval;

import java.util.List;

public record EvalCaseResult(
        String id,
        String question,
        boolean answerable,
        boolean retrievalHit,
        boolean keywordHit,
        boolean refused,
        List<String> retrievedDocIds,
        String answer) {
}
