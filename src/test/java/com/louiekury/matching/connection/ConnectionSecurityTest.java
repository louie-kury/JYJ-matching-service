package com.louiekury.matching.connection;

import com.louiekury.matching.connection.adapter.out.LiveKitTokenAdapter;
import com.louiekury.matching.connection.application.ConnectionRoom;
import com.louiekury.matching.connection.application.ConnectionStore;
import com.louiekury.matching.connection.application.ConnectionTokenPort;
import com.louiekury.matching.connection.application.CreateConnectionService;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConnectionSecurityTest {
    private static final String SECRET = "01234567890123456789012345678901";

    @Test void issuedTokenIsSignedAndLimitedToTheVerifiedParticipantAndRoom() throws Exception {
        UUID participant = UUID.randomUUID();
        var token = new LiveKitTokenAdapter(mock(com.louiekury.matching.connection.application.ChatMessageStore.class), "api-key", SECRET, "wss://example.livekit.cloud")
            .createToken(new ConnectionRoom(UUID.randomUUID().toString(), "server-room", "VIDEO"), participant);
        SignedJWT jwt = SignedJWT.parse(token.getParticipantToken());
        assertTrue(jwt.verify(new MACVerifier(SECRET)));
        var claims = jwt.getJWTClaimsSet();
        assertEquals("api-key", claims.getIssuer());
        assertEquals(participant.toString(), claims.getSubject());
        Map<String, Object> video = claims.getJSONObjectClaim("video");
        assertEquals("server-room", video.get("room"));
        assertEquals(Boolean.TRUE, video.get("roomJoin"));
        long validity = claims.getExpirationTime().getTime() - claims.getIssueTime().getTime();
        assertTrue(validity > 0 && validity <= 300_000);
        assertEquals("READY", token.getStatus());
        assertFalse(token.getParticipantToken().contains(SECRET));
    }

    @Test void insecureServerUrlOrAbsentSecretCannotIssueToken() {
        ConnectionRoom room = new ConnectionRoom(UUID.randomUUID().toString(), "server-room", "VIDEO");
        assertThrows(BusinessException.class, () -> new LiveKitTokenAdapter(mock(com.louiekury.matching.connection.application.ChatMessageStore.class), "key", SECRET, "ws://example.com").createToken(room, UUID.randomUUID()));
        assertThrows(BusinessException.class, () -> new LiveKitTokenAdapter(mock(com.louiekury.matching.connection.application.ChatMessageStore.class), "key", "", "wss://example.com").createToken(room, UUID.randomUUID()));
    }

    @Test void malformedRequestAndInvalidKeysCannotCreateRoom() {
        ConsultationRequestVerifier verifier = mock(ConsultationRequestVerifier.class);
        ConnectionStore store = mock(ConnectionStore.class);
        ConnectionTokenPort tokens = mock(ConnectionTokenPort.class);
        when(verifier.authenticate("bearer")).thenReturn(UUID.randomUUID());
        var service = new CreateConnectionService(verifier, store, tokens);
        assertThrows(BusinessException.class, () -> service.create("bearer", "not-uuid", "key"));
        assertThrows(BusinessException.class, () -> service.create("bearer", UUID.randomUUID().toString(), " "));
        assertThrows(BusinessException.class, () -> service.create("bearer", UUID.randomUUID().toString(), "a".repeat(129)));
        verifyNoInteractions(store, tokens);
    }

    @Test void failedRoomAuthorizationDoesNotIssueToken() {
        ConsultationRequestVerifier verifier = mock(ConsultationRequestVerifier.class);
        ConnectionStore store = mock(ConnectionStore.class);
        ConnectionTokenPort tokens = mock(ConnectionTokenPort.class);
        UUID user = UUID.randomUUID(), request = UUID.randomUUID();
        when(verifier.authenticate("bearer")).thenReturn(user);
        when(store.createOrGet(user, request, "key")).thenThrow(new BusinessException(com.louiekury.matching.shared.exception.ErrorCode.NOT_FOUND));
        var service = new CreateConnectionService(verifier, store, tokens);
        assertThrows(BusinessException.class, () -> service.create("bearer", request.toString(), "key"));
        verifyNoInteractions(tokens);
    }
    @Test void preparedChatDoesNotClaimThatParticipantsAreConnected() {
        var messages = mock(com.louiekury.matching.connection.application.ChatMessageStore.class);
        var result = new LiveKitTokenAdapter(messages, "", "", "")
            .createToken(new ConnectionRoom(UUID.randomUUID().toString(), "server-room", "CHAT"), UUID.randomUUID());
        assertEquals("CHAT", result.getChannel());
        assertEquals("PREPARED", result.getStatus());
        assertNull(result.getParticipantToken());
        assertNull(result.getServerUrl());
        verify(messages).assertAvailable();
    }


    @Test void failedConnectionPreparationCanBeRetriedWithoutClaimingSuccess() {
        ConsultationRequestVerifier verifier = mock(ConsultationRequestVerifier.class);
        ConnectionStore store = mock(ConnectionStore.class);
        ConnectionTokenPort tokens = mock(ConnectionTokenPort.class);
        UUID user = UUID.randomUUID();
        UUID request = UUID.randomUUID();
        ConnectionRoom room = new ConnectionRoom(UUID.randomUUID().toString(), "existing-room", "CHAT");
        when(verifier.authenticate("bearer")).thenReturn(user);
        when(store.createOrGet(user, request, "retry-key")).thenReturn(room);
        when(tokens.createToken(room, user))
            .thenThrow(new BusinessException(com.louiekury.matching.shared.exception.ErrorCode.UPSTREAM_UNAVAILABLE))
            .thenReturn(new com.louiekury.matching.connection.application.ConnectionResult(
                room.getConsultationId(), "CHAT", "PREPARED", null, null));
        var service = new CreateConnectionService(verifier, store, tokens);

        assertThrows(BusinessException.class, () -> service.create("bearer", request.toString(), "retry-key"));
        var result = service.create("bearer", request.toString(), "retry-key");
        assertEquals(room.getConsultationId(), result.getConsultationId());
        assertEquals("PREPARED", result.getStatus());
        verify(store, times(2)).createOrGet(user, request, "retry-key");
    }

    @Test void chatClosedDuringPreparationIsRejectedAfterPreparation() {
        var verifier = mock(ConsultationRequestVerifier.class);
        var store = mock(ConnectionStore.class);
        var tokens = mock(ConnectionTokenPort.class);
        UUID user = UUID.randomUUID(), request = UUID.randomUUID();
        var room = new ConnectionRoom(UUID.randomUUID().toString(), "room", "CHAT");
        when(verifier.authenticate("bearer")).thenReturn(user);
        when(store.createOrGet(user, request, "key")).thenReturn(room);
        when(tokens.createToken(room, user)).thenAnswer(invocation -> {
            doThrow(new BusinessException(com.louiekury.matching.shared.exception.ErrorCode.STATE_CONFLICT))
                .when(store).ensureChatOpen(user, request, room);
            return new com.louiekury.matching.connection.application.ConnectionResult(room.getConsultationId(), "CHAT", "PREPARED", null, null);
        });
        var error = assertThrows(BusinessException.class, () -> new CreateConnectionService(verifier, store, tokens).create("bearer", request.toString(), "key"));
        assertEquals(com.louiekury.matching.shared.exception.ErrorCode.STATE_CONFLICT, error.getErrorCode());
        var order = inOrder(store, tokens);
        order.verify(store).createOrGet(user, request, "key");
        order.verify(tokens).createToken(room, user);
        order.verify(store).ensureChatOpen(user, request, room);
    }

    @Test void openChatStillReturnsPrepared() {
        var verifier = mock(ConsultationRequestVerifier.class);
        var store = mock(ConnectionStore.class);
        var tokens = mock(ConnectionTokenPort.class);
        UUID user = UUID.randomUUID(), request = UUID.randomUUID();
        var room = new ConnectionRoom(UUID.randomUUID().toString(), "room", "CHAT");
        when(verifier.authenticate("bearer")).thenReturn(user);
        when(store.createOrGet(user, request, "key")).thenReturn(room);
        when(tokens.createToken(room, user)).thenReturn(new com.louiekury.matching.connection.application.ConnectionResult(room.getConsultationId(), "CHAT", "PREPARED", null, null));
        var result = new CreateConnectionService(verifier, store, tokens).create("bearer", request.toString(), "key");
        assertEquals("PREPARED", result.getStatus());
        verify(store).ensureChatOpen(user, request, room);
    }

}
