package com.louiekury.matching.connection.application;

import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;

@Service
@RequiredArgsConstructor
public class CreateConnectionService implements CreateConnectionUseCase {

    private final ConsultationRequestVerifier verifier;
    private final ConnectionStore store;
    private final ConnectionTokenPort tokens;

    @Override
    public ConnectionResult create(String authorization, String requestId, String idempotencyKey) {
        UUID accountId = verifier.authenticate(authorization);
        UUID id;
        try {
            id = UUID.fromString(requestId);
            if (!id.toString().equalsIgnoreCase(requestId)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128
            || !idempotencyKey.matches("[\\x21-\\x7E]+")) throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        ConnectionRoom room;
        try {
            room = store.createOrGet(accountId, id, idempotencyKey);
        } catch (DataAccessException | CannotCreateTransactionException exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE, exception);
        }
        ConnectionResult result = tokens.createToken(room, accountId);
        if ("CHAT".equals(room.getChannel())) {
            try {
                store.ensureChatOpen(accountId, id, room);
            } catch (DataAccessException | CannotCreateTransactionException exception) {
                throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE, exception);
            }
        }
        return result;
    }
}
