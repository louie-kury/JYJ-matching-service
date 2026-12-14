package com.louiekury.matching.connection.application;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ChatMessage {

    private final String id;
    private final long sequence;
    private final String senderId;
    private final String text;
    private final String createdAt;
}
