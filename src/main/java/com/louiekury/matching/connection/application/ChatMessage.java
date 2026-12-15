package com.louiekury.matching.connection.application;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ChatMessage {

    @Schema(description = "메시지 ID")
    private final String id;
    @Schema(description = "방 안에서 증가하는 메시지 순번")
    private final long sequence;
    @Schema(description = "메시지를 보낸 계정 ID")
    private final String senderId;
    @Schema(description = "메시지 내용")
    private final String text;
    @Schema(description = "메시지 생성 시각")
    private final String createdAt;
}
