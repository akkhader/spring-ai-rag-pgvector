# spring-ai-rag-pgvector

Retrieval-augmented generation over a small shipping-policy knowledge base, built with
**Spring AI 2.1.1** and **Spring Boot 4.2.1**. Answers come from documents retrieved by
`QuestionAnswerAdvisor` out of a **pgvector** store, every answer returns its sources and
token usage, and a bundled **13-question eval set** checks retrieval, answer accuracy and
refusal behaviour offline.

The whole pipeline runs with **no API key, no network and no Docker** (in-memory vector
store + deterministic local models). The production profile swaps in PostgreSQL/pgvector.

## Stack

| Layer | Choice |
|---|---|
| Java | 17 baseline (`--release 17`); raise `<java.version>` for 21/25 |
| Spring Boot | 4.2.1 |
| Spring AI | 2.1.1 — `spring-ai-client-chat`, `spring-ai-rag`, `spring-ai-vector-store-advisor`, `spring-ai-vector-store`, `spring-ai-pgvector-store` |
| Vector store | `PgVectorStore` (profile default) or `SimpleVectorStore` (`app.vector-store=memory`) |
| Database | `pgvector/pgvector:pg16` via `docker-compose.yml` |
| Models | Offline `LocalEmbeddingModel` (256-dim hashed bag of words) and `ExtractiveChatModel` (extractive answerer / refusal) — swap the two beans in `AiConfig` for a provider starter |

## Request flow

```
POST /api/ask {"question": "..."}
  │
  ├─ AnswerService.validate .......... blank, <5 or >500 chars -> 400
  │
  ├─ ChatClient + QuestionAnswerAdvisor
  │     ├─ embed the question (EmbeddingModel)
  │     ├─ vectorStore.similaritySearch(topK=4, threshold=0.2)
  │     ├─ inject the retrieved chunks into the prompt under the advisor's template
  │     └─ ChatModel.call(prompt) -> answer + usage
  │
  └─ 200 {answer, sources[{docId, title, snippet, score}], model, promptTokens, completionTokens, totalTokens}
```

If no chunk clears the similarity threshold, no document is added to the prompt and the
assistant refuses ("I don't have enough information ...") instead of inventing an answer.

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/ask` | `{"question":"..."}` → answer, cited sources, token usage |
| POST | `/api/kb/reindex` | Re-chunk and re-embed `classpath:kb/*.md` with deterministic ids (`docId#n`) |
| POST | `/api/eval/run` | Run the eval set and return per-question results + pass/fail against thresholds |
| GET | `/actuator/health`, `/actuator/prometheus` | Health and ingestion/metrics |

## Run it

### Without Docker (in-memory store)

```bash
mvn spring-boot:run -Dspring-boot.run.arguments=--app.vector-store=memory
```

```bash
curl -s -X POST localhost:8080/api/ask -H 'content-type: application/json' \
  -d '{"question":"Which document is missing for a cross-border customs hold?"}'
```

### With pgvector

```bash
docker compose up -d          # pgvector/pgvector:pg16 on :5432 (db rag, user rag, password rag)
mvn spring-boot:run           # app.vector-store=pgvector by default; schema + extension created on boot
```

`PgVectorStore` runs `CREATE EXTENSION IF NOT EXISTS vector` and creates the `rag_documents`
table on first use (`initializeSchema(true)`). The bundled offline embedder produces
256-dimensional vectors, so the table is created with `vector(256)`.

### Run the eval set

```bash
curl -s -X POST localhost:8080/api/eval/run
```

Expected output with the offline models:

```json
{"totalCases":13,"answerableCases":10,"unanswerableCases":3,
 "retrievalHitRate":1.0,"keywordAccuracy":1.0,"refusalAccuracy":1.0,"passed":true, "...":"..."}
```

## Knowledge base

Seven markdown documents under `src/main/resources/kb/` — delivery timelines, customs
holds, failed delivery and re-attempts, address changes, damaged or lost shipments,
refunds and cash on delivery, restricted items. `KnowledgeBaseLoader` strips the `#`
title, splits each document into paragraph chunks and attaches `docId`, `title` and
`chunk` metadata. All policy text is illustrative sample content for the demo, not a
real carrier's terms.

## Eval set

`src/main/resources/eval/questions.tsv` — 13 rows: id, question, expected docId,
expected keyword, answerable flag. Per answerable question the evaluator checks:

1. **Retrieval hit** — expected document is among the cited sources.
2. **Keyword hit** — answer contains the expected fact.
3. **Refusal** (unanswerable questions only) — assistant declines instead of answering.

`RagEvaluator` compares the rates with `app.rag.eval.*` thresholds and returns `passed`.
The integration test asserts the thresholds are met, so a prompt or model change that
breaks retrieval or grounding fails the build.

## Design decisions

**Advisor, not hand-rolled prompt assembly.** `QuestionAnswerAdvisor` performs the
similarity search and injects context into the prompt; the service only reads the answer,
the retrieved documents (`QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS`) and usage from the
`ChatClientResponse`. Swapping to `RetrievalAugmentationAdvisor` or a custom template is a
one-line change.

**Citations are first-class.** The API returns `sources` with `docId`, `title`, snippet
and similarity score, so an answer can always be traced back to the paragraph it came from.

**Deterministic ids make re-ingestion idempotent.** Chunks are keyed `docId#n`; running
`/api/kb/reindex` overwrites the same rows instead of duplicating them.

**Offline models by default.** `LocalEmbeddingModel` (hashed, lightly stemmed bag of
words, L2-normalised) and `ExtractiveChatModel` (sentence-overlap answerer with refusal)
make tests and demos reproducible with zero cost. The Spring AI interfaces are the only
contract the rest of the code sees — replace the two beans in `AiConfig` with a provider
starter (Ollama, OpenAI, ...) to use a real LLM and embeddings; re-run `/api/eval/run` to
see how a real model scores on the same set.

**Two stores, one interface.** `app.vector-store=memory` uses `SimpleVectorStore` for
tests and laptops without Docker; `pgvector` uses `PgVectorStore` with cosine distance
and no index (HNSW/IVFFlat are a config change for larger corpora).

## Tests

```bash
mvn test                  # 15 tests, no Docker, no network, no API key
mvn test -Pintegration    # adds the Testcontainers pgvector test (needs Docker)
```

| Class | Tests | Covers |
|---|---:|---|
| `LocalEmbeddingModelTest` | 5 | dimensions, unit norm, determinism, related vs unrelated similarity, stemming |
| `ExtractiveChatModelTest` | 2 | answers from context, refuses when nothing matches, usage metadata |
| `KnowledgeBaseLoaderTest` | 3 | all 7 documents loaded, metadata and stable ids, deterministic |
| `RagIntegrationTest` | 5 | `/api/ask` answer + sources + usage, out-of-scope refusal, 400 validation, full eval set passes, reindex idempotent |
| `PgVectorStoreIntegrationTest` (`integration` tag) | 1 | real pgvector container: schema creation, ingest, retrieve, answer |

## What this does not cover

- **Sample corpora only.** Seven short documents; chunking is paragraph-based, not a
  token-aware splitter, and there is no overlap between chunks.
- **Extractive local model.** `ExtractiveChatModel` only stitches together sentences from
  the retrieved context; it does not paraphrase or reason. The eval set is tuned to what
  this pipeline can prove — use a real provider model for open-ended answers.
- **No reranking, hybrid search or query rewriting.** Plain cosine search over one
  embedding model; a production setup would add BM25 hybrid retrieval and a reranker.
- **No conversation memory.** Each `/api/ask` is a single turn.
- **No auth or rate limiting.** Add Spring Security and a gateway before exposing it.
- **`/api/kb/reindex` assumes deterministic ids.** Switching embedding models changes
  vector dimensions; recreate the table (the builder sets `vector(256)` for the offline
  embedder).

## License

MIT
