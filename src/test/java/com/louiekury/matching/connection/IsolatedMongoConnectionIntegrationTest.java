package com.louiekury.matching.connection;

import com.louiekury.matching.connection.adapter.out.MongoChatMessageStore;
import com.louiekury.matching.shared.exception.BusinessException;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "I40_ISOLATED_MONGO_URI", matches = ".+")
class IsolatedMongoConnectionIntegrationTest {
    @Test void recoversAllMessagesAfterPagingAndPreservesIdempotency() {
        var store = new MongoChatMessageStore(System.getenv("I40_ISOLATED_MONGO_URI"), "isolated_connection_test");
        org.springframework.test.util.ReflectionTestUtils.setField(store, "activeProfile", "test");
        String room = UUID.randomUUID().toString();
        try {
            for (int i = 0; i < 105; i++) store.send(room, "guardian", "key-" + i, "message-" + i);
            var first = store.recent(room, 0);
            var second = store.recent(room, first.get(99).getSequence());
            assertEquals(100, first.size());
            assertEquals(5, second.size());
            assertEquals(101, second.get(0).getSequence());
            assertEquals(105, second.get(4).getSequence());
            assertEquals(1, store.send(room, "guardian", "key-0", "message-0").getSequence());
            assertThrows(BusinessException.class, () -> store.send(room, "guardian", "key-0", "different"));
            assertEquals(105, store.recent(room, 100).get(4).getSequence());
        } finally { store.close(); }
    }

    @Test void concurrentMessagesReceiveUniqueContinuousSequence() throws Exception {
        var store = new MongoChatMessageStore(System.getenv("I40_ISOLATED_MONGO_URI"), "isolated_connection_test");
        org.springframework.test.util.ReflectionTestUtils.setField(store, "activeProfile", "test");
        String room = UUID.randomUUID().toString();
        var executor = Executors.newFixedThreadPool(8);
        try {
            var jobs = IntStream.range(0, 30).<java.util.concurrent.Callable<Long>>mapToObj(i ->
                () -> store.send(room, "sender", "key-" + i, "message-" + i).getSequence()).toList();
            var results = executor.invokeAll(jobs);
            for (var result : results) result.get();
            var messages = store.recent(room, 0);
            assertEquals(30, messages.size());
            assertEquals(IntStream.rangeClosed(1, 30).mapToLong(i -> i).boxed().toList(), messages.stream().map(m -> m.getSequence()).toList());
        } finally { executor.shutdown(); executor.awaitTermination(10, TimeUnit.SECONDS); store.close(); }
    }
}
