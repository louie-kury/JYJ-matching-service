package com.louiekury.matching.connection.application;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ConnectionResult {

    @Schema(description = "생성하거나 재사용한 실제 상담 ID")
    private final String consultationId;
    @Schema(description = "상담 방식: CHAT 또는 VIDEO")
    private final String channel;
    @Schema(description = "연결 준비 상태. 실제 참가자 연결 여부는 나타내지 않습니다")
    private final String status;
    @Schema(description = "화상 서버 주소. 채팅에서는 null")
    private final String serverUrl;
    @Schema(description = "화상 참여 토큰. 채팅에서는 null이며 타인에게 공유하면 안 됩니다")
    private final String participantToken;
}
