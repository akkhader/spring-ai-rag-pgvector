package com.khaderbasha.rag;

import com.khaderbasha.rag.ingest.IngestionService;
import com.khaderbasha.rag.rag.AnswerResponse;
import com.khaderbasha.rag.rag.AnswerService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in integration test: starts pgvector/pgvector:pg16, lets PgVectorStore
 * create the extension and table, ingests the knowledge base and answers a
 * question. Run with: mvn test -Pintegration (requires Docker).
 */
@Testcontainers
@Tag("integration")
@SpringBootTest(properties = {
        "app.vector-store=pgvector",
        "app.rag.ingest-on-startup=false",
        "app.rag.similarity-threshold=0.2"
})
class PgVectorStoreIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private IngestionService ingestionService;

    @Autowired
    private AnswerService answerService;

    @Test
    void pgvectorStoresChunksAndRetrievesTheRightPolicy() {
        IngestionService.IngestResult result = ingestionService.ingest();
        assertThat(result.documents()).isEqualTo(7);

        AnswerResponse response = answerService.answer("Which document is missing for a cross-border customs hold?");

        assertThat(response.answer()).contains("commercial invoice");
        assertThat(response.sources()).isNotEmpty();
        assertThat(response.sources().stream().map(s -> s.docId())).contains("customs-holds");
    }
}
