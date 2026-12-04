package team.anonyms.athletelink.requestservice.services.kafka;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import team.anonyms.athletelink.requestservice.config.KafkaTopicProperties;
import team.anonyms.athletelink.requestservice.dto.kafka.ActivityRequestStartedDto;
import team.anonyms.athletelink.requestservice.dto.kafka.NotificationMessage;
import team.anonyms.athletelink.requestservice.entities.OutboxEvent;
import team.anonyms.athletelink.requestservice.enums.ParticipantRole;
import team.anonyms.athletelink.requestservice.repositories.OutboxEventRepository;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KafkaOutboxTests {
    @Mock OutboxEventRepository repository;
    @Mock KafkaTopicProperties topics;
    @Mock ObjectMapper objectMapper;
    @Mock KafkaTemplate<UUID, String> kafkaTemplate;
    @InjectMocks KafkaProducerService producer;

    @Test
    void startSnapshotKeepsItsEventIdAndSerializedPayload() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        ActivityRequestStartedDto command = new ActivityRequestStartedDto(eventId, requestId, "Футбол", 3,
                UUID.randomUUID(), List.of(new ActivityRequestStartedDto.Participant(
                UUID.randomUUID(), UUID.randomUUID(), ParticipantRole.ORGANIZER)));
        when(topics.activityRequestsChanges()).thenReturn("activity.requests.changes");
        when(objectMapper.writeValueAsString(command)).thenReturn("{\"type\":\"ACTIVITY_REQUEST_STARTED\"}");

        producer.enqueueStartedRequest(command);

        var saved = org.mockito.ArgumentCaptor.forClass(OutboxEvent.class);
        verify(repository).save(saved.capture());
        assertEquals(eventId, saved.getValue().getId());
        assertEquals(requestId, saved.getValue().getAggregateId());
        assertEquals("activity.requests.changes", saved.getValue().getTopic());
        assertEquals("{\"type\":\"ACTIVITY_REQUEST_STARTED\"}", saved.getValue().getPayload());
        assertNull(saved.getValue().getPublishedAt());
    }

    @Test
    void notificationGoesToNotificationServiceKeyedByItsRequest() throws Exception {
        UUID requestId = UUID.randomUUID();
        var email = NotificationMessage.email("organizer@example.com", "Your activity has not started", "Text");
        when(topics.notificationMessages()).thenReturn("notification.messages");
        when(objectMapper.writeValueAsString(email)).thenReturn("{\"notificationType\":\"EMAIL\"}");

        producer.enqueueNotification(requestId, email);

        var saved = org.mockito.ArgumentCaptor.forClass(OutboxEvent.class);
        verify(repository).save(saved.capture());
        assertNotNull(saved.getValue().getId());
        assertEquals(requestId, saved.getValue().getAggregateId());
        assertEquals("notification.messages", saved.getValue().getTopic());
    }

    @Test
    void emptyOutboxDoesNotSendAnything() {
        OutboxDeliveryService delivery = new OutboxDeliveryService(repository, kafkaTemplate);

        assertFalse(delivery.publishNext());

        verify(repository).findFirstByPublishedAtIsNullOrderByCreatedAtAscIdAsc();
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void failedKafkaSendLeavesEventPendingForRetry() {
        OutboxEvent event = new OutboxEvent(UUID.randomUUID(), UUID.randomUUID(), "activity.requests.changes", "{}");
        when(repository.findFirstByPublishedAtIsNullOrderByCreatedAtAscIdAsc())
                .thenReturn(Optional.of(event));
        when(kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker unavailable")));
        OutboxDeliveryService delivery = new OutboxDeliveryService(repository, kafkaTemplate);

        IllegalStateException exception = assertThrows(IllegalStateException.class, delivery::publishNext);
        assertEquals("Outbox publication failed for event " + event.getId(), exception.getMessage());
        assertNotNull(exception.getCause());
        assertNull(event.getPublishedAt());
    }

    @Test
    void successfulKafkaAckMarksEventPublished() {
        OutboxEvent event = new OutboxEvent(UUID.randomUUID(), UUID.randomUUID(), "game.commands", "{}");
        when(repository.findFirstByPublishedAtIsNullOrderByCreatedAtAscIdAsc())
                .thenReturn(Optional.of(event));
        when(kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload()))
                .thenReturn(CompletableFuture.completedFuture(null));
        OutboxDeliveryService delivery = new OutboxDeliveryService(repository, kafkaTemplate);

        assertTrue(delivery.publishNext());

        assertNotNull(event.getPublishedAt());
    }

    @Test
    @SuppressWarnings("unchecked")
    void interruptedSendPreservesPendingEventAndInterruptFlag() throws Exception {
        OutboxEvent event = new OutboxEvent(UUID.randomUUID(), UUID.randomUUID(), "game.commands", "{}");
        CompletableFuture<org.springframework.kafka.support.SendResult<UUID, String>> future =
                org.mockito.Mockito.mock(CompletableFuture.class);
        when(repository.findFirstByPublishedAtIsNullOrderByCreatedAtAscIdAsc())
                .thenReturn(Optional.of(event));
        when(kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload()))
                .thenReturn(future);
        when(future.get(10, TimeUnit.SECONDS)).thenThrow(new InterruptedException("Interrupted"));
        OutboxDeliveryService delivery = new OutboxDeliveryService(repository, kafkaTemplate);

        try {
            IllegalStateException exception = assertThrows(IllegalStateException.class, delivery::publishNext);
            assertEquals("Outbox publication interrupted", exception.getMessage());
            assertNull(event.getPublishedAt());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }
}
