package com.ultikits.plugins.social.service;

import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendshipData;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class MenuCacheTest {
    @ParameterizedTest @ValueSource(booleans = {true, false})
    void invalidationDuringLoadDoesNotPublishStaleRows(boolean blocks) throws Exception {
        var owner = UUID.randomUUID();
        var loads = new AtomicInteger();
        var reading = new CountDownLatch(1);
        var release = new CompletableFuture<Void>();
        var service = new FriendService() {
            private void read() {
                loads.incrementAndGet();
                reading.countDown();
                release.orTimeout(5, TimeUnit.SECONDS).join();
            }
            @Override public List<FriendshipData> menuFriends(UUID id) { read(); return List.of(); }
            @Override public List<BlacklistData> menuBlocks(UUID id) { read(); return List.of(); }
        };
        Runnable lookup = () -> {
            if (blocks) service.getBlacklist(owner);
            else service.getFriends(owner);
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var load = pool.submit(lookup);
            assertThat(reading.await(5, TimeUnit.SECONDS)).isTrue();
            var clear = pool.submit(() -> service.clearCache(owner));
            try {
                clear.get(100, TimeUnit.MILLISECONDS);
            } catch (TimeoutException waitingForLoad) {
                // Atomic cache fills serialize eviction behind the pending read.
            } finally {
                release.complete(null);
            }
            load.get();
            clear.get();
            lookup.run();
            assertThat(loads.get()).isEqualTo(2);
        }
    }
}
