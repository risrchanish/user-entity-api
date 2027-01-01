package com.syncvault.file_service.ai;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChunkingServiceTest {

    private final ChunkingService service = new ChunkingService(2000, 300, 150);

    @Test
    void blankTextGivesNoChunks() {
        assertTrue(service.chunk(null).isEmpty());
        assertTrue(service.chunk("   \n ").isEmpty());
    }

    @Test
    void shortTextIsOneChunk() {
        List<String> chunks = service.chunk("Invoice total is 500 dollars.");
        assertEquals(1, chunks.size());
        assertEquals("Invoice total is 500 dollars.", chunks.get(0));
    }

    @Test
    void longTextIsSplitAndNoChunkExceedsTheSize() {
        String text = "Payment is due within thirty days of the invoice date. ".repeat(200);
        List<String> chunks = service.chunk(text);
        assertTrue(chunks.size() > 1);
        chunks.forEach(c -> assertTrue(c.length() <= 2000, "chunk too long: " + c.length()));
    }

    @Test
    void neighbouringChunksOverlap() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            text.append("Sentence ").append(i).append(" is about contracts. ");
        }
        List<String> chunks = service.chunk(text.toString());
        String tailOfFirst = chunks.get(0).substring(chunks.get(0).length() - 60);
        assertTrue(chunks.get(1).contains(tailOfFirst.substring(30)),
                "the start of chunk 2 should repeat the end of chunk 1");
    }

    @Test
    void textWithoutSpacesStillTerminates() {
        assertEquals(3, service.chunk("x".repeat(5000)).size());
    }

    @Test
    void chunkCountIsCapped() {
        ChunkingService capped = new ChunkingService(100, 10, 3);
        assertEquals(3, capped.chunk("word ".repeat(1000)).size());
    }

    @Test
    void overlapMustBeSmallerThanChunkSize() {
        assertThrows(IllegalArgumentException.class, () -> new ChunkingService(100, 100, 10));
    }
}
