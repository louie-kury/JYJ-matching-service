package com.louiekury.matching.request;

import com.louiekury.matching.request.adapter.out.client.UnavailableConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class MatchingIdentityVerifierTest {
    private static final String SECRET = "test-only-secret-0123456789abcdef";
    private static final UUID OWNER = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID OTHER = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID PET = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID SUBJECT = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> body = new AtomicReference<>("{\"data\":{\"petId\":\"" + PET + "\",\"name\":\"루이\"}}");
    private final AtomicReference<String> forwarded = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private HttpServer gateway;

    @BeforeEach void startGateway() throws Exception {
        gateway = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gateway.createContext("/", exchange -> {
            calls.incrementAndGet();
            forwarded.set(exchange.getRequestHeaders().getFirst("Authorization"));
            path.set(exchange.getRequestURI().getPath());
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        gateway.start();
    }
    @AfterEach void stopGateway() { gateway.stop(0); }

    private String token(UUID owner, long issued, long expires, String audience, String signingSecret) throws Exception {
        String claims = "{\"iss\":\"gateway\",\"sub\":\"" + owner + "\",\"accountId\":\"" + owner
            + "\",\"aud\":[\"" + audience + "\"],\"jti\":\"test-jti\",\"iat\":" + issued + ",\"exp\":" + expires + "}";
        JWSObject jwt = new JWSObject(new JWSHeader(JWSAlgorithm.HS256), new Payload(claims));
        jwt.sign(new MACSigner(signingSecret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }
    private String validToken() throws Exception {
        long now = Instant.now().getEpochSecond();
        return token(OWNER, now, now + 120, "matching-service", SECRET);
    }
    private String bearer(UUID owner) throws Exception {
        long now = Instant.now().getEpochSecond();
        return "Bearer " + token(owner, now, now + 120, "auth", SECRET);
    }
    private MockHttpServletRequest request(String internal, String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Account-Id", OWNER.toString());
        request.addHeader("X-Internal-Token", internal);
        request.addHeader("Authorization", authorization);
        return request;
    }
    private UnavailableConsultationRequestVerifier verifier(MockHttpServletRequest request) {
        return new UnavailableConsultationRequestVerifier(request, SECRET, "http://127.0.0.1:" + gateway.getAddress().getPort(), profiles("test"));
    }
    private MockEnvironment profiles(String value) {
        var environment = new MockEnvironment();
        if (!value.isBlank()) environment.setActiveProfiles(value.split(","));
        return environment;
    }
    private void expect(ErrorCode code, MockHttpServletRequest request, String bearer) {
        BusinessException exception = assertThrows(BusinessException.class, () -> verifier(request).verify(bearer, PET, SUBJECT));
        assertEquals(code, exception.getErrorCode());
    }

    @Test void validIdentityAndOwnedPetReturnsAuthenticatedOwner() throws Exception {
        String bearer = bearer(OWNER);
        assertEquals(OWNER, verifier(request(validToken(), bearer)).verify(bearer, PET, SUBJECT).getCaregiverId());
        assertEquals(1, calls.get());
        assertEquals(bearer, forwarded.get());
        assertEquals("/pet-service/api/pets/" + PET, path.get());
    }
    @Test void mismatchedBearerIdentityCannotReachPet() throws Exception {
        String bearer = bearer(OTHER);
        expect(ErrorCode.AUTHENTICATION_REQUIRED, request(validToken(), bearer), bearer);
        assertEquals(0, calls.get());
    }
    @Test void forgedInternalSignatureCannotReachPet() throws Exception {
        String bearer = bearer(OWNER);
        long now = Instant.now().getEpochSecond();
        String forged = token(OWNER, now, now + 120, "matching-service", "different-test-secret-0123456789");
        expect(ErrorCode.AUTHENTICATION_REQUIRED, request(forged, bearer), bearer);
        assertEquals(0, calls.get());
    }
    @Test void expiredInternalTokenCannotReachPet() throws Exception {
        String bearer = bearer(OWNER);
        long now = Instant.now().getEpochSecond();
        expect(ErrorCode.AUTHENTICATION_REQUIRED, request(token(OWNER, now - 240, now - 120, "matching-service", SECRET), bearer), bearer);
        assertEquals(0, calls.get());
    }
    @Test void wrongAudienceCannotReachPet() throws Exception {
        String bearer = bearer(OWNER);
        long now = Instant.now().getEpochSecond();
        expect(ErrorCode.AUTHENTICATION_REQUIRED, request(token(OWNER, now, now + 120, "pet-service", SECRET), bearer), bearer);
        assertEquals(0, calls.get());
    }
    @Test void duplicatedAuthorizationHeaderCannotReachPet() throws Exception {
        String bearer = bearer(OWNER);
        var request = request(validToken(), bearer);
        request.addHeader("Authorization", bearer);
        expect(ErrorCode.AUTHENTICATION_REQUIRED, request, bearer);
        assertEquals(0, calls.get());
    }
    @Test void petNotFoundIsNotFound() throws Exception {
        status.set(404);
        String bearer = bearer(OWNER);
        expect(ErrorCode.NOT_FOUND, request(validToken(), bearer), bearer);
    }
    @Test void gatewayAuthenticationFailureIsUnauthorized() throws Exception {
        status.set(401);
        String bearer = bearer(OWNER);
        expect(ErrorCode.AUTHENTICATION_REQUIRED, request(validToken(), bearer), bearer);
    }
    @Test void plaintextGatewayInProductionIsRejected() throws Exception {
        String bearer = bearer(OWNER);
        var request = request(validToken(), bearer);
        var verifier = new UnavailableConsultationRequestVerifier(request, SECRET, "http://127.0.0.1:" + gateway.getAddress().getPort(), profiles("prod"));
        var error = assertThrows(BusinessException.class, () -> verifier.verify(bearer, PET, SUBJECT));
        assertEquals(ErrorCode.UPSTREAM_UNAVAILABLE, error.getErrorCode());
        assertEquals(0, calls.get());
    }
    @Test void developmentProfileAllowsConfiguredHttpGateway() throws Exception {
        String authorization = bearer(OWNER);
        var verifier = new UnavailableConsultationRequestVerifier(request(validToken(), authorization), SECRET,
            "http://localhost:" + gateway.getAddress().getPort(), profiles("dev"));
        assertEquals(OWNER, verifier.verify(authorization, PET, SUBJECT).getCaregiverId());
        assertEquals(authorization, forwarded.get());
        assertEquals("/pet-service/api/pets/" + PET, path.get());
    }

    @Test void missingProfileRejectsHttpGateway() throws Exception {
        assertHttpRejectedForProfile("");
    }

    @Test void multipleProfilesRejectHttpGateway() throws Exception {
        assertHttpRejectedForProfile("dev,prod");
    }

    @Test void testProfileRejectsNonLoopbackHttpGateway() throws Exception {
        assertHttpRejectedForProfile("test");
    }

    private void assertHttpRejectedForProfile(String profile) throws Exception {
        String authorization = bearer(OWNER);
        var verifier = new UnavailableConsultationRequestVerifier(request(validToken(), authorization), SECRET,
            "http://localhost:" + gateway.getAddress().getPort(), profiles(profile));
        var error = assertThrows(BusinessException.class, () -> verifier.verify(authorization, PET, SUBJECT));
        assertEquals(ErrorCode.UPSTREAM_UNAVAILABLE, error.getErrorCode());
        assertEquals(0, calls.get());
    }

    @Test void developmentRejectsGatewayUrlWithPath() throws Exception {
        assertDevelopmentUrlRejected("/unexpected");
    }

    @Test void developmentRejectsGatewayUrlWithQuery() throws Exception {
        assertDevelopmentUrlRejected("?unexpected=value");
    }

    @Test void developmentRejectsGatewayUrlWithFragment() throws Exception {
        assertDevelopmentUrlRejected("#unexpected");
    }

    private void assertDevelopmentUrlRejected(String suffix) throws Exception {
        String authorization = bearer(OWNER);
        var verifier = new UnavailableConsultationRequestVerifier(request(validToken(), authorization), SECRET,
            "http://127.0.0.1:" + gateway.getAddress().getPort() + suffix, profiles("dev"));
        var error = assertThrows(BusinessException.class, () -> verifier.verify(authorization, PET, SUBJECT));
        assertEquals(ErrorCode.UPSTREAM_UNAVAILABLE, error.getErrorCode());
        assertEquals(0, calls.get());
    }

    @Test void developmentRejectsGatewayUrlWithUserInfo() throws Exception {
        String authorization = bearer(OWNER);
        var verifier = new UnavailableConsultationRequestVerifier(request(validToken(), authorization), SECRET,
            "http://name@127.0.0.1:" + gateway.getAddress().getPort(), profiles("dev"));
        var error = assertThrows(BusinessException.class, () -> verifier.verify(authorization, PET, SUBJECT));
        assertEquals(ErrorCode.UPSTREAM_UNAVAILABLE, error.getErrorCode());
        assertEquals(0, calls.get());
    }

    @Test void developmentDoesNotForwardBearerOnRedirect() throws Exception {
        AtomicInteger redirected = new AtomicInteger();
        HttpServer destination = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        destination.createContext("/", exchange -> {
            redirected.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        destination.start();
        gateway.createContext("/pet-service/api/pets/" + PET, exchange -> {
            exchange.getResponseHeaders().add("Location", "http://127.0.0.1:" + destination.getAddress().getPort() + "/");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        try {
            String authorization = bearer(OWNER);
            var verifier = new UnavailableConsultationRequestVerifier(request(validToken(), authorization), SECRET,
                "http://127.0.0.1:" + gateway.getAddress().getPort(), profiles("dev"));
            var error = assertThrows(BusinessException.class, () -> verifier.verify(authorization, PET, SUBJECT));
            assertEquals(ErrorCode.UPSTREAM_UNAVAILABLE, error.getErrorCode());
            assertEquals(0, redirected.get());
        } finally {
            destination.stop(0);
        }
    }

    @Test void gatewayFailureIsUnavailable() throws Exception {
        status.set(503);
        String bearer = bearer(OWNER);
        expect(ErrorCode.UPSTREAM_UNAVAILABLE, request(validToken(), bearer), bearer);
    }
    @Test void snapshotNameComesFromAuthenticatedPetResponse() throws Exception {
        String authorization = bearer(OWNER);
        var result = verifier(request(validToken(), authorization)).verify(authorization, PET, SUBJECT);
        assertEquals("루이", result.getPetName());
        assertEquals(authorization, forwarded.get());
    }

    @Test void missingPetNameIsUnavailable() throws Exception {
        body.set("{\"data\":{\"petId\":\"" + PET + "\"}}");
        String authorization = bearer(OWNER);
        expect(ErrorCode.UPSTREAM_UNAVAILABLE, request(validToken(), authorization), authorization);
    }

    @Test void mismatchedPetIdentifierIsUnavailable() throws Exception {
        body.set("{\"data\":{\"petId\":\"" + OTHER + "\",\"name\":\"루이\"}}");
        String authorization = bearer(OWNER);
        expect(ErrorCode.UPSTREAM_UNAVAILABLE, request(validToken(), authorization), authorization);
    }

    @Test void malformedPetResponseIsUnavailable() throws Exception {
        body.set("not-json");
        String authorization = bearer(OWNER);
        expect(ErrorCode.UPSTREAM_UNAVAILABLE, request(validToken(), authorization), authorization);
    }

    @Test void blankPetNameIsUnavailable() throws Exception {
        body.set("{\"data\":{\"petId\":\"" + PET + "\",\"name\":\"  \"}}");
        String authorization = bearer(OWNER);
        expect(ErrorCode.UPSTREAM_UNAVAILABLE, request(validToken(), authorization), authorization);
    }

    @Test void oversizedPetResponseIsUnavailable() throws Exception {
        body.set("x".repeat(65537));
        String authorization = bearer(OWNER);
        expect(ErrorCode.UPSTREAM_UNAVAILABLE, request(validToken(), authorization), authorization);
    }

    @Test void stalledGatewayBodyTimesOut() throws Exception {
        CountDownLatch releaseBody = new CountDownLatch(1);
        gateway.createContext("/pet-service/api/pets/" + PET, exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write(1);
            exchange.getResponseBody().flush();
            try { releaseBody.await(15, TimeUnit.SECONDS); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        String authorization = bearer(OWNER);
        var incoming = request(validToken(), authorization);
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(6), () ->
                expect(ErrorCode.UPSTREAM_UNAVAILABLE, incoming, authorization));
        } finally { releaseBody.countDown(); }
    }
    @Test void gatewayUnauthorizedIsNotHiddenByStalledErrorBody() throws Exception {
        expectErrorBeforeStalledBody(401, ErrorCode.AUTHENTICATION_REQUIRED);
    }

    @Test void petNotFoundIsNotHiddenByStalledErrorBody() throws Exception {
        expectErrorBeforeStalledBody(404, ErrorCode.NOT_FOUND);
    }

    private void expectErrorBeforeStalledBody(int httpStatus, ErrorCode expected) throws Exception {
        CountDownLatch releaseBody = new CountDownLatch(1);
        gateway.createContext("/pet-service/api/pets/" + PET, exchange -> {
            exchange.sendResponseHeaders(httpStatus, 0);
            exchange.getResponseBody().write(1);
            exchange.getResponseBody().flush();
            try { releaseBody.await(10, TimeUnit.SECONDS); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        String authorization = bearer(OWNER);
        var incoming = request(validToken(), authorization);
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> expect(expected, incoming, authorization));
        } finally { releaseBody.countDown(); }
    }

}
