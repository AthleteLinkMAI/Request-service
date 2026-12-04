package team.anonyms.athletelink.requestservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.kafka.topics")
public record KafkaTopicProperties(
        String usersToCreate,
        String usersToUpdate,
        String usersToDelete,
        String activityRequestsChanges,
        String gameReplies,
        String notificationMessages,
        String requestParticipantChanges
) {
}
