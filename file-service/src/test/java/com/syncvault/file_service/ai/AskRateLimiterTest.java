package com.syncvault.file_service.ai;

import com.syncvault.file_service.exception.RateLimitExceededException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AskRateLimiterTest {

    @Test
    void blocksAfterTheLimitForThatUserOnly() {
        AskRateLimiter limiter = new AskRateLimiter(2);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        limiter.check(alice);
        limiter.check(alice);
        assertThrows(RateLimitExceededException.class, () -> limiter.check(alice));
        assertDoesNotThrow(() -> limiter.check(bob));
    }
}
