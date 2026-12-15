package com.louiekury.matching.offer;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.Filters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class VetRatings {

    private static final Logger log = LoggerFactory.getLogger(VetRatings.class);
    private static volatile MongoClient client;
    private static volatile String database = "";

    private VetRatings() {
    }

    static Map<String, Double> load(List<String> veterinarians) {
        if (veterinarians.isEmpty()) {
            return Map.of();
        }
        MongoClient mongo = client();
        if (mongo == null || database.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Double> scores = new HashMap<>();
            for (Document row : mongo.getDatabase(database).getCollection("consult_ratings").aggregate(List.of(
                Aggregates.match(Filters.and(Filters.eq("role", "caregiver"), Filters.in("targetVetUuid", veterinarians))),
                Aggregates.group("$targetVetUuid", Accumulators.avg("avg", "$score"))))) {
                Object id = row.get("_id");
                Object average = row.get("avg");
                if (id != null && average instanceof Number number) {
                    scores.put(id.toString(), number.doubleValue());
                }
            }
            return scores;
        } catch (RuntimeException exception) {
            log.warn("Vet rating lookup skipped");
            return Map.of();
        }
    }

    private static MongoClient client() {
        if (client != null) {
            return client;
        }
        String uri = System.getenv("CHAT_MONGODB_URI");
        if (uri == null || uri.isBlank()) {
            uri = System.getenv("MATCHING_RATING_MONGO_URI");
        }
        if (uri == null || uri.isBlank()) {
            return null;
        }
        synchronized (VetRatings.class) {
            if (client != null) {
                return client;
            }
            ConnectionString connection = new ConnectionString(uri);
            String name = connection.getDatabase();
            if (name == null || name.isBlank()) {
                return null;
            }
            database = name;
            client = MongoClients.create(MongoClientSettings.builder()
                .applyConnectionString(connection)
                .applyToClusterSettings(settings -> settings.serverSelectionTimeout(1, TimeUnit.SECONDS))
                .build());
            return client;
        }
    }
}
