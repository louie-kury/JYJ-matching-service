package com.louiekury.matching.connection.application;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ConnectionResult {

    private final String consultationId;
    private final String channel;
    private final String status;
    private final String serverUrl;
    private final String participantToken;
}
