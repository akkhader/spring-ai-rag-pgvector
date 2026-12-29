package com.khaderbasha.rag.eval;

import java.util.List;

public record EvaluationReport(
        int totalCases,
        int answerableCases,
        int unanswerableCases,
        double retrievalHitRate,
        double keywordAccuracy,
        double refusalAccuracy,
        boolean passed,
        List<EvalCaseResult> results) {
}
