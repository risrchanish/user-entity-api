package com.syncvault.file_service.ai;

import com.syncvault.file_service.entity.FileMetadata;
import com.syncvault.file_service.service.S3Service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
public class FileAiCoordinator {

    private final S3Service s3Service;
    private final DocumentTextExtractor textExtractor;
    private final DocumentSummarizationService documentSummarizationService;
    private final EmbeddingService embeddingService;
    private final ChunkIndexingService chunkIndexingService;

    public FileAiCoordinator(S3Service s3Service,
                              DocumentTextExtractor textExtractor,
                              DocumentSummarizationService documentSummarizationService,
                              EmbeddingService embeddingService,
                              ChunkIndexingService chunkIndexingService) {
        this.s3Service = s3Service;
        this.textExtractor = textExtractor;
        this.documentSummarizationService = documentSummarizationService;
        this.embeddingService = embeddingService;
        this.chunkIndexingService = chunkIndexingService;
    }

    public void processAsync(UUID fileId, UUID userId, String s3Key, String mimeType) {
        Thread.ofVirtual()
                .name("ai-extract-" + fileId)
                .start(() -> {
                    byte[] bytes = s3Service.downloadFile(s3Key);
                    String text;
                    try (InputStream in = new ByteArrayInputStream(bytes)) {
                        text = textExtractor.extractText(in, mimeType);
                    } catch (IOException ex) {
                        throw new UncheckedIOException(ex);
                    }

                    Thread.ofVirtual()
                            .name("ai-summary-" + fileId)
                            .start(() -> documentSummarizationService.processAndPersist(fileId, text));

                    Thread.ofVirtual()
                            .name("ai-embed-" + fileId)
                            .start(() -> embeddingService.generateAndStore(fileId, userId, text));

                    Thread.ofVirtual()
                            .name("ai-chunks-" + fileId)
                            .start(() -> chunkIndexingService.indexChunks(fileId, userId, text));
                });
    }

    /**
     * Backfill for files uploaded before RAG existed: one background thread walks the files one by one
     * (sequentially on purpose, so we do not flood OpenAI or trip the circuit breaker).
     */
    public void reindexChunksAsync(UUID userId, List<FileMetadata> files) {
        Thread.ofVirtual()
                .name("ai-reindex-" + userId)
                .start(() -> {
                    for (FileMetadata file : files) {
                        try {
                            byte[] bytes = s3Service.downloadFile(file.getS3Key());
                            String text;
                            try (InputStream in = new ByteArrayInputStream(bytes)) {
                                text = textExtractor.extractText(in, file.getMimeType());
                            }
                            chunkIndexingService.indexChunks(file.getId(), userId, text);
                        } catch (Exception ex) {
                            log.warn("Reindex failed for file {}: {}", file.getId(), ex.getMessage());
                        }
                    }
                    log.info("Reindex finished for user {} ({} files)", userId, files.size());
                });
    }
}