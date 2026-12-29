package com.khaderbasha.rag.eval;

import com.khaderbasha.rag.ai.ExtractiveChatModel;
import com.khaderbasha.rag.config.RagProperties;
import com.khaderbasha.rag.rag.AnswerResponse;
import com.khaderbasha.rag.rag.AnswerService;
import com.khaderbasha.rag.rag.SourceRef;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Small offline eval harness. For answerable questions it checks two things:
 * the expected document is among the retrieved sources (retrieval hit) and the
 * answer contains the expected fact (keyword hit). For unanswerable questions
 * it checks that the assistant refuses instead of inventing an answer.
 */
@Component
public class RagEvaluator {

    private static final String REFUSAL_MARKER = "don't have enough information";

    private final AnswerService answerService;
    private final RagProperties properties;

    public RagEvaluator(AnswerService answerService, RagProperties properties) {
        this.answerService = answerService;
        this.properties = properties;
    }

    public EvaluationReport run() {
        List<EvalCase> cases = loadCases();
        List<EvalCaseResult> results = new ArrayList<>();

        int answerable = 0;
        int unanswerable = 0;
        int retrievalHits = 0;
        int keywordHits = 0;
        int refusals = 0;

        for (EvalCase evalCase : cases) {
            AnswerResponse response = answerService.answer(evalCase.question());
            String answer = response.answer() == null ? "" : response.answer();
            String lowerAnswer = answer.toLowerCase(Locale.ROOT);

            List<String> retrievedDocIds = response.sources().stream()
                    .map(SourceRef::docId)
                    .distinct()
                    .toList();
            boolean refused = lowerAnswer.contains(REFUSAL_MARKER);
            boolean docHit = evalCase.expectedDocId() != null
                    && retrievedDocIds.contains(evalCase.expectedDocId());
            boolean keywordHit = evalCase.expectedKeyword() != null
                    && lowerAnswer.contains(evalCase.expectedKeyword().toLowerCase(Locale.ROOT));

            if (evalCase.answerable()) {
                answerable++;
                if (docHit) {
                    retrievalHits++;
                }
                if (keywordHit) {
                    keywordHits++;
                }
            } else {
                unanswerable++;
                if (refused) {
                    refusals++;
                }
            }

            results.add(new EvalCaseResult(
                    evalCase.id(), evalCase.question(), evalCase.answerable(),
                    docHit, keywordHit, refused, retrievedDocIds, answer));
        }

        double retrievalHitRate = rate(retrievalHits, answerable);
        double keywordAccuracy = rate(keywordHits, answerable);
        double refusalAccuracy = rate(refusals, unanswerable);

        RagProperties.Eval thresholds = properties.getEval();
        boolean passed = retrievalHitRate >= thresholds.getMinRetrievalHitRate()
                && keywordAccuracy >= thresholds.getMinKeywordAccuracy()
                && refusalAccuracy >= thresholds.getMinRefusalAccuracy();

        return new EvaluationReport(
                cases.size(), answerable, unanswerable,
                round(retrievalHitRate), round(keywordAccuracy), round(refusalAccuracy),
                passed, results);
    }

    private List<EvalCase> loadCases() {
        ClassPathResource resource = new ClassPathResource("eval/questions.tsv");
        List<EvalCase> cases = new ArrayList<>();
        try {
            for (String line : resource.getContentAsString(StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] columns = line.split("\t", -1);
                if (columns.length < 5) {
                    throw new IllegalStateException("Malformed eval row: " + line);
                }
                cases.add(new EvalCase(
                        columns[0].trim(),
                        columns[1].trim(),
                        columns[2].isBlank() ? null : columns[2].trim(),
                        columns[3].isBlank() ? null : columns[3].trim(),
                        Boolean.parseBoolean(columns[4].trim())));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to read eval/questions.tsv", e);
        }
        return cases;
    }

    private static double rate(int hits, int total) {
        return total == 0 ? 1.0 : (double) hits / total;
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
