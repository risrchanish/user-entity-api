package com.syncvault.file_service.ai;

import com.syncvault.aisdk.LLMClient;
import com.syncvault.aisdk.model.EmbeddingResponse;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * RAG indexing: chunk the text, embed every chunk, then swap the file's old chunks for the new ones.
 * The slow embedding calls run outside the DB transaction so no connection is held while we wait on OpenAI.
 */
@Component
@Slf4j
public class ChunkIndexingService {

    private static final String DELETE_SQL = "DELETE FROM file_chunks WHERE file_id = ?";
    private static final String INSERT_SQL =
            "INSERT INTO file_chunks (id, file_id, user_id, chunk_index, content, embedding, created_at) " +
                    "VALUES (?, ?, ?, ?, ?, CAST(? AS vector), NOW())";

    private final ChunkingService chunkingService;
    private final JdbcTemplate jdbcTemplate;
    private final LLMClient llmClient;
    private final TransactionTemplate transactionTemplate;

    public ChunkIndexingService(ChunkingService chunkingService,
                                JdbcTemplate jdbcTemplate,
                                LLMClient llmClient,
                                TransactionTemplate transactionTemplate) {
        this.chunkingService = chunkingService;
        this.jdbcTemplate = jdbcTemplate;
        this.llmClient = llmClient;
        this.transactionTemplate = transactionTemplate;
    }

    public void indexChunks(UUID fileId, UUID userId, String extractedText) {
        List<String> chunks = chunkingService.chunk(extractedText);
        if (chunks.isEmpty()) {
            log.info("No extractable text for file {} — skipping RAG indexing.", fileId);
            return;
        }

        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            try {
                EmbeddingResponse response = llmClient.embed(chunks.get(i));
                rows.add(new Object[]{UUID.randomUUID(), fileId, userId, i, chunks.get(i),
                        toVectorLiteral(response.embedding())});
            } catch (CallNotPermittedException ex) {
                // Breaker is open: stop hammering OpenAI and keep the chunks embedded so far.
                log.warn("Circuit breaker open while indexing file {} at chunk {} — stopping early.", fileId, i);
                break;
            } catch (Exception ex) {
                // One bad chunk must not lose the whole file.
                log.warn("Embedding failed for chunk {} of file {}: {}", i, fileId, ex.getMessage());
            }
        }

        if (rows.isEmpty()) {
            log.warn("No chunk could be embedded for file {} — keeping any previous chunks.", fileId);
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.update(DELETE_SQL, fileId);
            jdbcTemplate.batchUpdate(INSERT_SQL, rows);
        });
        log.info("Indexed {} of {} chunks for file {}", rows.size(), chunks.size(), fileId);
    }

    private static String toVectorLiteral(float[] embedding) {
        return "[" + IntStream.range(0, embedding.length)
                .mapToObj(i -> String.valueOf(embedding[i]))
                .collect(Collectors.joining(",")) + "]";
    }
}
