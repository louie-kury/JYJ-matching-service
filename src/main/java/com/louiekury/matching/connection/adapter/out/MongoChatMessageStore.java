package com.louiekury.matching.connection.adapter.out;

import com.louiekury.matching.connection.application.ChatMessage;
import com.louiekury.matching.connection.application.ChatMessageStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.Updates;
import com.mongodb.client.model.Filters;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

@Repository
public class MongoChatMessageStore implements ChatMessageStore {

    private final String uri;
    private final String database;
    private volatile MongoClient client;
    @Value("${spring.profiles.active:}")
    private String activeProfile = "";

    public MongoChatMessageStore(@Value("${CHAT_MONGODB_URI:}") String uri,
        @Value("${CHAT_MONGODB_DATABASE:}") String database) {
        this.uri = uri;
        this.database = database;
    }

    private synchronized MongoCollection<Document> collection() {
        if (uri.isBlank() || database.isBlank()) throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        if (client == null) {
            var connection = new ConnectionString(uri);
            boolean localTest = "test".equals(activeProfile)
                && Boolean.TRUE.equals(connection.isDirectConnection())
                && Boolean.FALSE.equals(connection.getSslEnabled())
                && connection.getHosts().size() == 1
                && connection.getHosts().get(0).matches("127\\.0\\.0\\.1:[0-9]{1,5}");
            var settings = MongoClientSettings.builder().applyConnectionString(connection)
                .applyToClusterSettings(builder -> builder.serverSelectionTimeout(3, TimeUnit.SECONDS))
                .applyToSslSettings(builder -> builder.enabled(!localTest).invalidHostNameAllowed(false))
                .timeout(5, TimeUnit.SECONDS).build();
            client = MongoClients.create(settings);
        }
        return client.getDatabase(database).getCollection("chat_messages");
    }

    @Override
    public void assertAvailable() {
        try {
            collection().find(new Document("_id", "__readiness__")).limit(1).first();
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        }
    }

    @Override
    public ChatMessage send(String room, String account, String key, String text) {
        try {
            String id = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest((room + "\\n" + account + "\\n" + key).getBytes(StandardCharsets.UTF_8)));
            var messages = collection();
            var counters = client.getDatabase(database).getCollection("chat_message_counters");
            try (var session = client.startSession()) {
                return session.withTransaction(() -> {
                    Document existing = messages.find(session, new Document("_id", id)).first();
                    if (existing != null) return validateExisting(existing, text);
                    Document counter = counters.findOneAndUpdate(session, new Document("_id", room),
                        Updates.inc("sequence", 1L), new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.AFTER));
                    if (counter == null) throw new IllegalStateException("Missing chat counter");
                    long sequence = ((Number) counter.get("sequence")).longValue();
                    Document doc = new Document("_id", id).append("roomId", room).append("senderId", account)
                        .append("text", text).append("sequence", sequence).append("createdAt", java.util.Date.from(Instant.now()));
                    messages.insertOne(session, doc);
                    return map(doc);
                });
            } catch (MongoWriteException exception) {
                if (exception.getError().getCode() != 11000) throw exception;
                Document existing = messages.find(new Document("_id", id)).first();
                if (existing == null) throw exception;
                return validateExisting(existing, text);
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        }
    }

    private ChatMessage validateExisting(Document existing, String text) {
        if (!text.equals(existing.getString("text"))) throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT);
        return map(existing);
    }

    @Override
    public List<ChatMessage> recent(String room, long after) {
        try {
            var result = new ArrayList<ChatMessage>();
            for (Document doc : collection().find(Filters.and(Filters.eq("roomId", room), Filters.gt("sequence", after)))
                .sort(Sorts.ascending("sequence")).limit(100)) result.add(map(doc));
            return result;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        }
    }

    private ChatMessage map(Document doc) {
        return new ChatMessage(doc.getString("_id"), ((Number) doc.get("sequence")).longValue(),
            doc.getString("senderId"), doc.getString("text"), doc.getDate("createdAt").toInstant().toString());
    }

    @PreDestroy
    public void close() { if (client != null) client.close(); }
}
