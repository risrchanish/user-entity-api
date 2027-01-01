package com.syncvault.file_service.dto;

import java.util.List;
import java.util.UUID;

public record AskResponse(
        String answer,
        List<Source> sources,
        int tokensUsed
) {
    public record Source(
            int ref,
            UUID fileId,
            String fileName,
            int chunkIndex,
            double relevanceScore,
            String snippet
    ) {
    }
}
