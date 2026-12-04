package team.anonyms.athletelink.requestservice.services.kafka;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import team.anonyms.athletelink.requestservice.dto.kafka.RequestStatusChangedDto;
import team.anonyms.athletelink.requestservice.dto.kafka.UserToCreate;
import team.anonyms.athletelink.requestservice.dto.kafka.UserToDelete;
import team.anonyms.athletelink.requestservice.dto.kafka.UserToUpdate;
import team.anonyms.athletelink.requestservice.entities.UserContact;
import team.anonyms.athletelink.requestservice.repositories.UserContactRepository;
import team.anonyms.athletelink.requestservice.services.ActivityRequestService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class KafkaConsumerService {
    private final ActivityRequestService activityRequestService;
    private final UserContactRepository userContactRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.topics.users-to-create}",
            groupId = "${spring.application.name}"
    )
    public void receiveUserToCreate(String payload) {
        UserToCreate user = deserialize(payload, UserToCreate.class);
        saveContact(user.userId(), user.email());
    }

    @KafkaListener(
            topics = "${app.kafka.topics.users-to-update}",
            groupId = "${spring.application.name}"
    )
    public void receiveUserToUpdate(String payload) {
        UserToUpdate user = deserialize(payload, UserToUpdate.class);
        // an update carries the current email, which also fills in users registered before contacts were kept
        saveContact(user.userId(), user.email());
    }

    @KafkaListener(
            topics = "${app.kafka.topics.users-to-delete}",
            groupId = "${spring.application.name}"
    )
    public void receiveUserToDelete(String payload) {
        UserToDelete user = deserialize(payload, UserToDelete.class);
        if (user == null || user.userId() == null) {
            throw new IllegalArgumentException("Deleted user ID is required.");
        }
        activityRequestService.removeDeletedUser(user.userId());
        userContactRepository.deleteById(user.userId());
    }

    private void saveContact(UUID userId, String email) {
        if (userId == null || email == null || email.isBlank()) {
            throw new IllegalArgumentException("User ID and email are required.");
        }
        userContactRepository.save(new UserContact(userId, email));
    }

    @KafkaListener(
            topics = "${app.kafka.topics.game-replies}",
            groupId = "${spring.application.name}"
    )
    public void receiveGameReply(String payload) {
        JsonNode envelope = deserialize(payload, JsonNode.class);
        if (envelope == null || !envelope.isObject()) {
            throw new IllegalArgumentException("Invalid Game Service reply envelope.");
        }
        String type = envelope.path("type").asText();
        if (type.isBlank()) {
            throw new IllegalArgumentException("Game Service reply type is required.");
        }
        switch (type) {
            case RequestStatusChangedDto.TYPE -> activityRequestService.applyGameStatus(
                    deserialize(payload, RequestStatusChangedDto.class));
            default -> log.atWarn()
                    .setMessage("Ignoring unsupported Game Service event")
                    .addKeyValue("eventType", type)
                    .log();
        }
    }

    private <T> T deserialize(String payload, Class<T> type) {
        try {
            return objectMapper.readValue(payload, type);
        } catch (Exception ex) {
            log.atError()
                    .setMessage("Invalid Kafka message")
                    .setCause(ex)
                    .addKeyValue("API endpoint", "N/A")
                    .addKeyValue("source", "kafka.consumer")
                    .addKeyValue("messageType", type.getSimpleName())
                    .log();
            throw new IllegalArgumentException("Invalid Kafka message", ex);
        }
    }
}
