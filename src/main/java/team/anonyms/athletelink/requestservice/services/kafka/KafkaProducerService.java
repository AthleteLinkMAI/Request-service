package team.anonyms.athletelink.requestservice.services.kafka;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import team.anonyms.athletelink.requestservice.config.KafkaTopicProperties;
import team.anonyms.athletelink.requestservice.dto.kafka.ActivityRequestStartedDto;
import team.anonyms.athletelink.requestservice.dto.kafka.NotificationMessage;
import team.anonyms.athletelink.requestservice.dto.kafka.RequestParticipantChangeDto;
import team.anonyms.athletelink.requestservice.entities.OutboxEvent;
import team.anonyms.athletelink.requestservice.repositories.OutboxEventRepository;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class KafkaProducerService {
    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTopicProperties topics;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueStartedRequest(ActivityRequestStartedDto event) {
        enqueueActivityRequest(event.eventId(), event.requestId(), event);
    }

    /** An email for Notification Service; keyed by the request it is about, so it can be cancelled. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueNotification(UUID requestId, NotificationMessage message) {
        enqueue(UUID.randomUUID(), requestId, topics.notificationMessages(), message, "notification");
    }

    /** Keyed by request ID, so Chat Service sees one request's joins and leaves in order. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueParticipantChange(RequestParticipantChangeDto event) {
        enqueue(event.eventId(), event.activityRequestId(), topics.requestParticipantChanges(), event,
                "request participant change");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelUnpublishedRequestNotifications(UUID requestId) {
        outboxEventRepository.deleteUnpublishedForRequestAndTopic(requestId, topics.notificationMessages());
    }

    private void enqueueActivityRequest(UUID eventId, UUID requestId, Object event) {
        enqueue(eventId, requestId, topics.activityRequestsChanges(), event, "Game Service command");
    }

    private void enqueue(UUID eventId, UUID requestId, String topic, Object event, String kind) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialize " + kind, ex);
        }
        outboxEventRepository.save(new OutboxEvent(eventId, requestId, topic, payload));
    }
}
