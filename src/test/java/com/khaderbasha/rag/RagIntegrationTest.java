package com.khaderbasha.rag;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.vector-store=memory",
                "app.rag.ingest-on-startup=true",
                "app.rag.similarity-threshold=0.2"
        })
class RagIntegrationTest {

    @Value("${local.server.port}")
    private int port;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void answersFromRetrievedPolicyWithSourcesAndUsage() throws Exception {
        HttpResponse<String> response = post("/api/ask",
                "{\"question\":\"Which document is missing for a cross-border customs hold?\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("commercial invoice")
                .contains("customs-holds")
                .contains("local-extractive-v1")
                .contains("\"totalTokens\"");
    }

    @Test
    void refusesQuestionsOutsideTheKnowledgeBase() throws Exception {
        HttpResponse<String> response = post("/api/ask",
                "{\"question\":\"What is the CEO's name?\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("don't have enough information");
    }

    @Test
    void rejectsMissingOrShortQuestionWith400() throws Exception {
        HttpResponse<String> response = post("/api/ask", "{\"question\":\"hi\"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("question must be");
    }

    @Test
    void evalSetPassesAgainstTheOfflinePipeline() throws Exception {
        HttpResponse<String> response = post("/api/eval/run", "{}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .as("eval report: %s", response.body())
                .contains("\"passed\":true")
                .contains("\"retrievalHitRate\":1.0")
                .contains("\"keywordAccuracy\":1.0")
                .contains("\"refusalAccuracy\":1.0")
                .contains("\"totalCases\":13");
    }

    @Test
    void reindexEndpointIsIdempotent() throws Exception {
        HttpResponse<String> first = post("/api/kb/reindex", "{}");
        HttpResponse<String> second = post("/api/kb/reindex", "{}");

        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(second.statusCode()).isEqualTo(200);
        assertThat(first.body()).contains("\"documents\":7");
        assertThat(second.body()).contains("\"documents\":7");
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
