package com.louiekury.matching.connection;

import com.louiekury.matching.connection.adapter.out.MongoChatMessageStore;
import com.louiekury.matching.connection.application.ChatMessage;
import com.louiekury.matching.connection.application.ChatMessageService;
import com.louiekury.matching.connection.application.ChatMessageStore;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatMessageServiceTest {
    private final ConsultationRequestVerifier verifier = mock(ConsultationRequestVerifier.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ChatMessageStore store = mock(ChatMessageStore.class);
    private final ChatMessageService service = new ChatMessageService(verifier, jdbc, store);
    private final UUID guardian = UUID.randomUUID(), vetAccount = UUID.randomUUID(), outsider = UUID.randomUUID(), request = UUID.randomUUID();

    @BeforeEach void setUp() {
        when(verifier.authenticate("guardian")).thenReturn(guardian);
        when(verifier.authenticate("vet")).thenReturn(vetAccount);
        when(verifier.authenticate("outsider")).thenReturn(outsider);
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<String>>any(), any(), any(), any())).thenAnswer(inv -> {
            String account = inv.getArgument(3);
            return account.equals(guardian.toString()) || account.equals(vetAccount.toString()) ? List.of("room") : List.of();
        });
    }

    @Test void guardianAndAssignedVeterinarianCanSendToTheSameRoom() {
        ChatMessage one = new ChatMessage("1", 1L, guardian.toString(), "hello", "2026-01-01T00:00:00Z");
        ChatMessage two = new ChatMessage("2", 2L, vetAccount.toString(), "reply", "2026-01-01T00:00:01Z");
        when(store.send("room", guardian.toString(), "k1", "hello")).thenReturn(one);
        when(store.send("room", vetAccount.toString(), "k2", "reply")).thenReturn(two);
        assertEquals("hello", service.send("guardian", request.toString(), "k1", "hello").getText());
        assertEquals("reply", service.send("vet", request.toString(), "k2", "reply").getText());
    }

    @Test void outsiderCannotReadOrSend() {
        assertThrows(BusinessException.class, () -> service.send("outsider", request.toString(), "key", "hello"));
        assertThrows(BusinessException.class, () -> service.recent("outsider", request.toString(), 0));
        verifyNoInteractions(store);
    }

    @Test void emptyAndTooLongMessagesAreRejectedBeforeStorage() {
        assertThrows(BusinessException.class, () -> service.send("guardian", request.toString(), "key", " "));
        assertThrows(BusinessException.class, () -> service.send("guardian", request.toString(), "key", "a".repeat(4001)));
        verifyNoInteractions(store);
    }

    @Test void readingPreservesStoreOrder() {
        var a = new ChatMessage("1", 1L, guardian.toString(), "first", "2026-01-01T00:00:00Z");
        var b = new ChatMessage("2", 2L, vetAccount.toString(), "second", "2026-01-01T00:00:01Z");
        when(store.recent("room", 0)).thenReturn(List.of(a, b));
        assertEquals(List.of("first", "second"), service.recent("guardian", request.toString(), 0).stream().map(ChatMessage::getText).toList());
    }

    @Test void missingMongoConfigurationIsUnavailableForWritesAndReads() {
        MongoChatMessageStore mongo = new MongoChatMessageStore("", "");
        assertThrows(BusinessException.class, () -> mongo.send("room", "account", "key", "message"));
        assertThrows(BusinessException.class, () -> mongo.recent("room", 0));
    }
    @Test void cursorIsPassedToStoreAndNegativeCursorIsRejected() {
        when(store.recent("room", 100)).thenReturn(List.of(new ChatMessage("101", 101L, guardian.toString(), "after", "2026-01-01T00:00:00Z")));
        assertEquals(101L, service.recent("guardian", request.toString(), 100).get(0).getSequence());
        assertThrows(BusinessException.class, () -> service.recent("guardian", request.toString(), -1));
        verify(store).recent("room", 100);
    }

}
