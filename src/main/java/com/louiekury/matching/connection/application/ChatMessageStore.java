package com.louiekury.matching.connection.application;

import java.util.List;

public interface ChatMessageStore {
    void assertAvailable();
    ChatMessage send(String room, String account, String key, String text);
    List<ChatMessage> recent(String room, long after);
}
