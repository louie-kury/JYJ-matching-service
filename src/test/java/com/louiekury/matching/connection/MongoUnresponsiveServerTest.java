package com.louiekury.matching.connection;

import com.louiekury.matching.connection.adapter.out.MongoChatMessageStore;
import com.louiekury.matching.shared.exception.BusinessException;
import java.net.ServerSocket;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MongoUnresponsiveServerTest {
    @Test void unresponsiveTlsPeerFailsWithinBoundedTime() throws Exception {
        try (var server = new ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            var executor = Executors.newSingleThreadExecutor();
            var accepted = executor.submit(() -> { try (var socket = server.accept()) { Thread.sleep(9000); } catch (Exception ignored) {} });
            var store = new MongoChatMessageStore("mongodb://127.0.0.1:" + server.getLocalPort() + "/?directConnection=true", "test_database");
            try {
                long start = System.nanoTime();
                assertThrows(BusinessException.class, store::assertAvailable);
                assertTrue(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start) < 8, "failure should be bounded");
            } finally { store.close(); accepted.cancel(true); executor.shutdownNow(); }
        }
    }
}
