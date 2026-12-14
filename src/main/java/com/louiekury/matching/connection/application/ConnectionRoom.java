package com.louiekury.matching.connection.application;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ConnectionRoom {

    private final String consultationId;
    private final String roomName;
    private final String channel;
}
