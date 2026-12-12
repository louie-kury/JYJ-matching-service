package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingStatusResponse;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.nimbusds.jwt.SignedJWT;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@RequiredArgsConstructor
public class MatchingStatusStreamWebAdapter {

    private static final int MAX_CONNECTIONS = 32;
    private static final long MAX_DURATION_MS = 60_000;
    private final ConsultationRequestVerifier verifier;
    private final MatchingRequestStore store;
    private final Semaphore capacity = new Semaphore(MAX_CONNECTIONS);
    // Each accepted connection has its own worker, so one slow client cannot block another.
    private final ScheduledThreadPoolExecutor workers = new ScheduledThreadPoolExecutor(MAX_CONNECTIONS);

    {
        workers.setRemoveOnCancelPolicy(true);
    }

    public SseEmitter stream(String authorization, String internalToken, UUID requestId) {
        UUID owner = verifier.authenticate(authorization);
        long tokenDeadline = expiresAt(authorization.substring(7), internalToken);
        if (tokenDeadline <= System.currentTimeMillis()) throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        MatchingRequest initial = store.findForStream(owner, requestId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        long deadline = Math.min(tokenDeadline, System.currentTimeMillis() + MAX_DURATION_MS);
        long duration = deadline - System.currentTimeMillis();
        if (duration <= 0) throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        MatchingStatusResponse initialStatus = MatchingStatusResponse.from(initial);
        if (!capacity.tryAcquire()) throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        SseEmitter emitter = new SseEmitter(duration);
        Subscription subscription = new Subscription(emitter, owner, requestId, initial.getStatus(), deadline);
        emitter.onCompletion(subscription::close);
        emitter.onTimeout(subscription::finish);
        emitter.onError(error -> subscription.close());
        try {
            emitter.send(SseEmitter.event().name("status").data(initialStatus));
            if (!"MATCHING".equals(initial.getStatus())) {
                subscription.finish();
            } else {
                subscription.future = workers.scheduleWithFixedDelay(subscription::poll, 1, 1, TimeUnit.SECONDS);
                if (subscription.closed.get()) subscription.future.cancel(false);
            }
        } catch (IOException | RuntimeException error) {
            subscription.finish();
        }
        return emitter;
    }

    private static long expiresAt(String bearerToken, String internalToken) {
        try {
            Date accessExpiry = SignedJWT.parse(bearerToken).getJWTClaimsSet().getExpirationTime();
            Date internalExpiry = SignedJWT.parse(internalToken).getJWTClaimsSet().getExpirationTime();
            if (accessExpiry == null || internalExpiry == null) throw new IllegalArgumentException();
            return Math.min(accessExpiry.getTime(), internalExpiry.getTime());
        } catch (Exception error) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
    }

    @PreDestroy
    public void shutdown() {
        workers.shutdownNow();
    }

    private final class Subscription {

        private final SseEmitter emitter;
        private final UUID owner;
        private final UUID requestId;
        private final long deadline;
        private final AtomicBoolean closed = new AtomicBoolean();
        private volatile ScheduledFuture<?> future;
        private boolean running;
        private boolean released;
        private String lastStatus;
        private int unchangedPolls;

        private Subscription(SseEmitter emitter, UUID owner, UUID requestId, String status, long deadline) {
            this.emitter = emitter;
            this.owner = owner;
            this.requestId = requestId;
            this.lastStatus = status;
            this.deadline = deadline;
        }

        private void poll() {
            synchronized (this) {
                if (closed.get()) return;
                running = true;
            }
            try {
                if (System.currentTimeMillis() >= deadline) { finish(); return; }
                MatchingRequest request = store.findForStream(owner, requestId).orElseThrow();
                if (closed.get() || System.currentTimeMillis() >= deadline) { finish(); return; }
                if (!lastStatus.equals(request.getStatus())) {
                    emitter.send(SseEmitter.event().name("status").data(MatchingStatusResponse.from(request)));
                    lastStatus = request.getStatus();
                    unchangedPolls = 0;
                    if (!"MATCHING".equals(lastStatus)) finish();
                } else if (++unchangedPolls >= 15) {
                    emitter.send(SseEmitter.event().comment("heartbeat"));
                    unchangedPolls = 0;
                }
            } catch (IOException | RuntimeException error) {
                finish();
            } finally {
                synchronized (this) { running = false; releaseIfClosed(); }
            }
        }

        private void finish() {
            close();
            emitter.complete();
        }

        private void close() {
            if (closed.compareAndSet(false, true)) {
                ScheduledFuture<?> task = future;
                if (task != null) task.cancel(false);
                synchronized (this) { releaseIfClosed(); }
            }
        }

        private void releaseIfClosed() {
            if (closed.get() && !running && !released) {
                released = true;
                capacity.release();
            }
        }
    }
}
