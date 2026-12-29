package com.khaderbasha.rag.web;

import com.khaderbasha.rag.eval.EvaluationReport;
import com.khaderbasha.rag.eval.RagEvaluator;
import com.khaderbasha.rag.ingest.IngestionService;
import com.khaderbasha.rag.rag.AnswerResponse;
import com.khaderbasha.rag.rag.AnswerService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class RagController {

    private final AnswerService answerService;
    private final IngestionService ingestionService;
    private final RagEvaluator evaluator;

    public RagController(AnswerService answerService, IngestionService ingestionService, RagEvaluator evaluator) {
        this.answerService = answerService;
        this.ingestionService = ingestionService;
        this.evaluator = evaluator;
    }

    @PostMapping("/ask")
    public AnswerResponse ask(@RequestBody AskRequest request) {
        return answerService.answer(request.question());
    }

    @PostMapping("/kb/reindex")
    public IngestionService.IngestResult reindex() {
        return ingestionService.ingest();
    }

    @PostMapping("/eval/run")
    public EvaluationReport runEval() {
        return evaluator.run();
    }

    public record AskRequest(String question) {
    }
}
