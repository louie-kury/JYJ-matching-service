package com.louiekury.matching.termination.application;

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
public class TerminationService {

    private final ConsultationRequestVerifier verifier;
    private final TerminationStore store;

    public TerminationAcceptance terminate(String authorization, String consultationId, String key) {
        UUID account = verifier.authenticate(authorization);
        UUID id = parse(consultationId);
        if (key == null || key.isBlank() || key.length() > 128 || !key.matches("[\\x21-\\x7E]+")) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        try {
            return store.terminate(account, id, key);
        } catch (DataAccessException | CannotCreateTransactionException e) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE, e);
        }
    }

    public TerminationStatus status(String authorization, String consultationId, String actionId) {
        UUID account = verifier.authenticate(authorization);
        UUID consultation = parse(consultationId);
        UUID action = parse(actionId);
        try {
            return store.status(account, consultation, action);
        } catch (DataAccessException | CannotCreateTransactionException e) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE, e);
        }
    }

    private UUID parse(String value) {
        try {
            UUID id = UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException();
            return id;
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
    }
}
