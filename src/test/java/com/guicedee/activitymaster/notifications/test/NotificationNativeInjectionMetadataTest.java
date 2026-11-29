package com.guicedee.activitymaster.notifications.test;

import com.google.inject.ImplementedBy;
import com.google.inject.Inject;
import com.guicedee.activitymaster.notifications.NotificationApi;
import com.guicedee.activitymaster.notifications.NotificationIdentityProvider;
import com.guicedee.activitymaster.notifications.NotificationService;
import com.guicedee.activitymaster.notifications.channels.EventBusNotificationChannel;
import com.guicedee.activitymaster.notifications.channels.INotificationTransport;
import com.guicedee.activitymaster.notifications.channels.NotificationDispatcher;
import com.guicedee.activitymaster.notifications.channels.WebhookNotificationChannel;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NotificationNativeInjectionMetadataTest {

    @Test
    void registersOnlyTheExactConstructorsAndInjectedFieldsOfTheBoundTypes() throws Exception {
        var boundTypes = List.of(
                NotificationApi.class,
                NotificationService.class,
                NotificationDispatcher.class,
                EventBusNotificationChannel.class,
                WebhookNotificationChannel.class,
                NotificationIdentityProvider.Deny.class,
                INotificationTransport.None.class);
        var resource = "META-INF/native-image/com.activity-master/notification-master/reachability-metadata.json";
        try (var stream = NotificationApi.class.getModule().getResourceAsStream(resource)) {
            assertNotNull(stream);
            var metadata = new JsonObject(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            assertEquals(Set.of("reflection"), metadata.fieldNames());
            var entries = metadata.getJsonArray("reflection");
            assertEquals(boundTypes.size(), entries.size());
            for (var type : boundTypes) {
                var matches = entries.stream()
                        .map(JsonObject.class::cast)
                        .filter(entry -> type.getName().equals(entry.getString("type")))
                        .toList();
                assertEquals(1, matches.size(), type.getName());
                var entry = matches.getFirst();
                var constructors = type.getConstructors();
                assertEquals(1, constructors.length, type.getName());
                var parameters = Arrays.stream(constructors[0].getParameterTypes())
                        .map(Class::getName)
                        .toList();
                assertEquals(
                        new JsonArray()
                                .add(new JsonObject()
                                        .put("name", "<init>")
                                        .put("parameterTypes", new JsonArray(parameters))),
                        entry.getJsonArray("methods"),
                        type.getName());

                var fields = Arrays.stream(type.getDeclaredFields())
                        .filter(f -> f.isAnnotationPresent(Inject.class))
                        .map(Field::getName)
                        .collect(Collectors.toSet());
                assertEquals(
                        fields.isEmpty() ? Set.of("type", "methods") : Set.of("type", "methods", "fields"),
                        entry.fieldNames(),
                        type.getName());
                var registered = entry.getJsonArray("fields", new JsonArray());
                assertEquals(fields.size(), registered.size(), type.getName());
                assertEquals(
                        fields,
                        registered.stream()
                                .map(JsonObject.class::cast)
                                .map(f -> {
                                    assertEquals(Set.of("name"), f.fieldNames());
                                    return f.getString("name");
                                })
                                .collect(Collectors.toSet()),
                        type.getName());
            }
        }
    }

    @Test
    void defaultsRemainFailClosed() {
        assertEquals(
                NotificationIdentityProvider.Deny.class,
                NotificationIdentityProvider.class
                        .getAnnotation(ImplementedBy.class)
                        .value());
        assertThrows(
                SecurityException.class,
                () -> new NotificationIdentityProvider.Deny().current().await().indefinitely());
        assertEquals(
                INotificationTransport.None.class,
                INotificationTransport.class.getAnnotation(ImplementedBy.class).value());
    }
}
