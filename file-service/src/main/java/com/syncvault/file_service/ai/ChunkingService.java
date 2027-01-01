package com.syncvault.file_service.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits extracted document text into overlapping chunks for RAG.
 * Sizes are in characters (about 4 characters per token), so 2000 chars is roughly 500 tokens.
 */
@Component
public class ChunkingService {

    private final int chunkSize;
    private final int overlap;
    private final int maxChunks;

    public ChunkingService(@Value("${syncvault.ai.rag.chunk-size:2000}") int chunkSize,
                           @Value("${syncvault.ai.rag.chunk-overlap:300}") int overlap,
                           @Value("${syncvault.ai.rag.max-chunks-per-file:150}") int maxChunks) {
        if (chunkSize <= 0 || overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException("chunk-overlap must be >= 0 and smaller than chunk-size");
        }
        this.chunkSize = chunkSize;
        this.overlap = overlap;
        this.maxChunks = maxChunks;
    }

    public List<String> chunk(String text) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return chunks;
        }

        String clean = text.replace("\r\n", "\n").replaceAll("\n{3,}", "\n\n").strip();
        int length = clean.length();
        int start = 0;

        while (start < length && chunks.size() < maxChunks) {
            int end = Math.min(start + chunkSize, length);
            if (end < length) {
                end = findBreakPoint(clean, start, end);
            }

            String piece = clean.substring(start, end).strip();
            if (!piece.isEmpty()) {
                chunks.add(piece);
            }
            if (end >= length) {
                break;
            }

            // Step back by the overlap so a sentence cut at the edge appears whole in the next chunk.
            int next = Math.max(end - overlap, start + 1);
            // Do not start the next chunk in the middle of a word.
            if (!Character.isWhitespace(clean.charAt(next - 1))) {
                int space = clean.indexOf(' ', next);
                if (space != -1 && space < end) {
                    next = space + 1;
                }
            }
            start = next;
        }
        return chunks;
    }

    /** Prefer to cut at a paragraph end, then a sentence end, then a space; otherwise cut hard at `end`. */
    private int findBreakPoint(String text, int start, int end) {
        int minEnd = start + chunkSize / 2;

        int paragraph = text.lastIndexOf("\n\n", end);
        if (paragraph >= minEnd) {
            return paragraph + 2;
        }
        int sentence = text.lastIndexOf(". ", end);
        if (sentence >= minEnd) {
            return sentence + 2;
        }
        int space = text.lastIndexOf(' ', end);
        if (space >= minEnd) {
            return space + 1;
        }
        return end;
    }
}
