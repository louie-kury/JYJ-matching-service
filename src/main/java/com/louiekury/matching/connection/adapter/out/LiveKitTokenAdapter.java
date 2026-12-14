package com.louiekury.matching.connection.adapter.out;

import com.louiekury.matching.connection.application.ConnectionResult;
import com.louiekury.matching.connection.application.ConnectionRoom;
import com.louiekury.matching.connection.application.ConnectionTokenPort;
import com.louiekury.matching.connection.application.ChatMessageStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LiveKitTokenAdapter implements ConnectionTokenPort {

    private final ChatMessageStore chats;
    private final String key;
    private final String secret;
    private final String url;

    public LiveKitTokenAdapter(ChatMessageStore chats, @Value("${LIVEKIT_API_KEY:}") String key,
        @Value("${LIVEKIT_API_SECRET:}") String secret, @Value("${LIVEKIT_URL:}") String url) {
        this.chats = chats;
        this.key = key;
        this.secret = secret;
        this.url = url;
    }

    @Override
    public ConnectionResult createToken(ConnectionRoom room, UUID participantId) {
        if ("CHAT".equals(room.getChannel())) {
            chats.assertAvailable();
            return new ConnectionResult(room.getConsultationId(), "CHAT", "PREPARED", null, null);
        }
        try {
            URI uri = URI.create(url);
            if (key.isBlank() || secret.getBytes(StandardCharsets.UTF_8).length < 32
                || !"wss".equals(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException();
            }
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(key).subject(participantId.toString())
                .issueTime(Date.from(now)).notBeforeTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(300)))
                .claim("video", Map.of("roomJoin", true, "room", room.getRoomName())).build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return new ConnectionResult(room.getConsultationId(), "VIDEO", "READY", url, jwt.serialize());
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        }
    }
}
