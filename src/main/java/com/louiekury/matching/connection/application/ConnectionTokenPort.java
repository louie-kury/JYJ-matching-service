package com.louiekury.matching.connection.application;

import java.util.UUID;

public interface ConnectionTokenPort {
    ConnectionResult createToken(ConnectionRoom room, UUID participantId);
}
