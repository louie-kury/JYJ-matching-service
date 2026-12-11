package com.louiekury.matching.request.adapter.out.client;

import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.dto.VerifiedPet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.json.JsonMapper;

@Component
public class UnavailableConsultationRequestVerifier implements ConsultationRequestVerifier {

    private static final JsonMapper JSON = JsonMapper.builder()
        .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    private final HttpServletRequest request;
    private final byte[] key;
    private final String gatewayBaseUrl;
    private final HttpClient client;
    private final boolean devProfile;
    private final boolean testProfile;

    public UnavailableConsultationRequestVerifier(HttpServletRequest request,
        @Value("${MATCHING_AUTH_INTERNAL_TOKEN_SECRET:}") String secret,
        @Value("${MATCHING_GATEWAY_BASE_URL:}") String gatewayBaseUrl,
        Environment environment) {
        this.request = request;
        this.key = secret.getBytes(StandardCharsets.UTF_8);
        this.gatewayBaseUrl = gatewayBaseUrl;
        String[] activeProfiles = environment.getActiveProfiles();
        this.devProfile = activeProfiles.length == 1 && "dev".equals(activeProfiles[0]);
        this.testProfile = activeProfiles.length == 1 && "test".equals(activeProfiles[0]);
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    }

    @Override
    public VerifiedPet verify(String authorization, UUID petId, UUID medicalSubjectId) {

        if (gatewayBaseUrl.isBlank()) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        }

        UUID caregiverId = authenticate(authorization);

        return new VerifiedPet(caregiverId, verifyPet(authorization, petId));
    }

    @Override
    public UUID authenticate(String authorization) {

        if (key.length < 32) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        }

        String accountId = singleHeader("X-Account-Id");
        String internalToken = singleHeader("X-Internal-Token");
        String bearer = singleHeader("Authorization");

        if (accountId == null || internalToken == null || bearer == null || !bearer.equals(authorization)
            || bearer.length() > 8192 || internalToken.length() > 8192 || !bearer.matches("(?i)^Bearer [^\\s]+$")) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }

        return verifyIdentity(accountId, internalToken, bearer.substring(7));
    }

    private String singleHeader(String name) {

        var values = request.getHeaders(name);

        if (values == null || !values.hasMoreElements()) return null;

        String value = values.nextElement();

        return values.hasMoreElements() || value == null || value.isBlank() || value.indexOf(',') >= 0 ? null : value;
    }

    private UUID verifyIdentity(String accountId, String internalToken, String accessToken) {
        try {
            UUID caregiverId = UUID.fromString(accountId);
            if (!caregiverId.toString().equals(accountId)) throw new IllegalArgumentException();
            SignedJWT jwt = SignedJWT.parse(internalToken);
            var header = JSON.readTree(jwt.getHeader().getParsedBase64URL().decode());
            JWSAlgorithm algorithm = key.length >= 64 ? JWSAlgorithm.HS512 : key.length >= 48 ? JWSAlgorithm.HS384 : JWSAlgorithm.HS256;
            if (!header.path("alg").isString() || header.has("zip")
                || !algorithm.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(new MACVerifier(key))) {
                throw new IllegalArgumentException();
            }
            var payload = JSON.readTree(jwt.getPayload().toBytes());
            var aud = payload.path("aud");
            var iat = payload.path("iat");
            var exp = payload.path("exp");
            var accessPayload = JSON.readTree(SignedJWT.parse(accessToken).getPayload().toBytes());
            if (!payload.path("iss").isString() || !"gateway".equals(payload.path("iss").asString())
                || !aud.isArray() || aud.size() != 1 || !aud.get(0).isString() || !"matching-service".equals(aud.get(0).asString())
                || !payload.path("sub").isString() || !accountId.equals(payload.path("sub").asString())
                || !payload.path("accountId").isString() || !accountId.equals(payload.path("accountId").asString())
                || !payload.path("jti").isString() || payload.path("jti").asString().isBlank()
                || !iat.isIntegralNumber() || !iat.canConvertToLong() || !exp.isIntegralNumber() || !exp.canConvertToLong()
                || !accessPayload.path("sub").isString() || !accountId.equals(accessPayload.path("sub").asString())) {
                throw new IllegalArgumentException();
            }
            long issued = iat.longValue();
            long expires = exp.longValue();
            long now = Instant.now().getEpochSecond();
            if (issued > now + 30 || expires <= now - 30 || issued >= expires || issued < expires - 300 || expires < 0 || issued < 0) {
                throw new IllegalArgumentException();
            }
            return caregiverId;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
    }

    private String verifyPet(String authorization, UUID petId) {
        try {
            URI base = URI.create(gatewayBaseUrl);
            if (base.getHost() == null || !("https".equals(base.getScheme())
                || ("http".equals(base.getScheme())
                    && (devProfile || (testProfile && "127.0.0.1".equals(base.getHost())))))
                || base.getRawUserInfo() != null || base.getRawQuery() != null || base.getRawFragment() != null
                || !(base.getRawPath().isEmpty() || "/".equals(base.getRawPath()))) {
                throw new IllegalArgumentException();
            }
            URI target = base.resolve("/pet-service/api/pets/" + petId);
            HttpRequest outbound = HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(3))
                .header("Authorization", authorization).GET().build();
            var pending = client.sendAsync(outbound, info -> new LimitedBodySubscriber(info.statusCode() != 200));
            HttpResponse<byte[]> response;
            try {
                response = pending.get(3, TimeUnit.SECONDS);
            } catch (TimeoutException exception) {
                pending.cancel(true);
                throw exception;
            } catch (InterruptedException exception) {
                pending.cancel(true);
                throw exception;
            }
            int status = response.statusCode();
            if (status == 404) throw new BusinessException(ErrorCode.NOT_FOUND);
            if (status == 401) throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
            if (status != 200) throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
            var data = JSON.readTree(response.body()).path("data");
            var responsePetId = data.path("petId");
            var responseName = data.path("name");
            if (!responsePetId.isString() || !petId.toString().equals(responsePetId.asString())
                || !responseName.isString()) throw new IllegalArgumentException();
            String name = responseName.asString();
            if (name.isBlank() || name.codePointCount(0, name.length()) > 50) throw new IllegalArgumentException();
            return name;
        } catch (BusinessException exception) {
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        }
    }
}
