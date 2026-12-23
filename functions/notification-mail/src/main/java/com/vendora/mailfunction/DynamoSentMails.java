package com.vendora.mailfunction;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;

/** Table with partition key {@code mail_key} (string) and TTL attribute {@code expires_at} (epoch seconds). */
class DynamoSentMails implements SentMails {

    private static final Duration REMEMBER = Duration.ofDays(7);

    private final DynamoDbClient dynamo;
    private final String table;
    private final Clock clock;

    DynamoSentMails(DynamoDbClient dynamo, String table, Clock clock) {
        this.dynamo = dynamo;
        this.table = table;
        this.clock = clock;
    }

    @Override
    public boolean contains(String key) {
        return dynamo.getItem(r -> r.tableName(table).consistentRead(true)
                .key(Map.of("mail_key", AttributeValue.fromS(key)))).hasItem();
    }

    @Override
    public void add(String key) {
        long expiresAt = clock.instant().plus(REMEMBER).getEpochSecond();
        dynamo.putItem(r -> r.tableName(table).item(Map.of(
                "mail_key", AttributeValue.fromS(key),
                "expires_at", AttributeValue.fromN(Long.toString(expiresAt)))));
    }
}
