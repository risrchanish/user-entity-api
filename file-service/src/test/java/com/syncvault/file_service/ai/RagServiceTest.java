package com.syncvault.file_service.ai;

import com.syncvault.aisdk.LLMClient;
import com.syncvault.aisdk.model.EmbeddingResponse;
import com.syncvault.aisdk.model.LLMResponse;
import com.syncvault.file_service.dto.AskResponse;
import com.syncvault.file_service.exception.SearchUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RagServiceTest {

    private NamedParameterJdbcTemplate jdbc;
    private LLMClient llm;
    private RagService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(NamedParameterJdbcTemplate.class);
        llm = mock(LLMClient.class);
        service = new RagService(jdbc, llm, new AskRateLimiter(100), 5, 0.0);
        when(llm.embed(anyString())).thenReturn(new EmbeddingResponse(new float[]{0.1f, 0.2f}, 3, "test"));
    }

    @SuppressWarnings("unchecked")
    private void retrievalReturns(List<RagService.RetrievedChunk> chunks) {
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class))).thenReturn((List) chunks);
    }

    @Test
    void noChunksMeansNoLlmCallAndAHonestAnswer() {
        retrievalReturns(List.of());

        AskResponse response = service.ask(userId, "What is the notice period?");

        assertEquals(RagService.NOT_FOUND_ANSWER, response.answer());
        assertTrue(response.sources().isEmpty());
        verify(llm, never()).completeWithSystem(anyString(), anyString());
    }

    @Test
    void answerComesWithNumberedSources() {
        UUID fileId = UUID.randomUUID();
        retrievalReturns(List.of(new RagService.RetrievedChunk(fileId, "contract.pdf", 2,
                "The notice period is 30 days.", 0.91)));
        when(llm.completeWithSystem(anyString(), anyString()))
                .thenReturn(new LLMResponse("30 days [1]", 100, 10, 110, "test"));

        AskResponse response = service.ask(userId, "What is the notice period?");

        assertEquals("30 days [1]", response.answer());
        assertEquals(1, response.sources().size());
        assertEquals(1, response.sources().get(0).ref());
        assertEquals("contract.pdf", response.sources().get(0).fileName());
        assertEquals(110, response.tokensUsed());
    }

    @Test
    void llmFailureBecomesServiceUnavailable() {
        retrievalReturns(List.of(new RagService.RetrievedChunk(UUID.randomUUID(), "a.txt", 0, "text", 0.9)));
        when(llm.completeWithSystem(anyString(), anyString())).thenThrow(new RuntimeException("boom"));

        assertThrows(SearchUnavailableException.class, () -> service.ask(userId, "q"));
    }

    @Test
    void embeddingFailureBecomesServiceUnavailable() {
        when(llm.embed(anyString())).thenThrow(new RuntimeException("boom"));

        assertThrows(SearchUnavailableException.class, () -> service.ask(userId, "q"));
    }

    @Test
    void promptNumbersTheExcerptsAndEndsWithTheQuestion() {
        String prompt = RagService.buildUserPrompt("Why?", List.of(
                new RagService.RetrievedChunk(UUID.randomUUID(), "a.txt", 0, "Alpha text", 0.9),
                new RagService.RetrievedChunk(UUID.randomUUID(), "b.txt", 1, "Beta text", 0.8)));

        assertTrue(prompt.contains("[1] (file: a.txt)"));
        assertTrue(prompt.contains("[2] (file: b.txt)"));
        assertTrue(prompt.endsWith("Question: Why?"));
    }
}
