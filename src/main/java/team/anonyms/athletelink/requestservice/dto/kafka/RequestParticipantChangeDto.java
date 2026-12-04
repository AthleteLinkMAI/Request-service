package team.anonyms.athletelink.requestservice.dto.kafka;

import java.util.UUID;

/**
 * Tells Chat Service who may write to a request's chat: accepted participants, the organizer included.
 * Pending applicants have not joined yet, so withdrawing or rejecting them sends nothing.
 */
public record RequestParticipantChangeDto(
        String type,
        UUID eventId,
        UUID activityRequestId,
        UUID userId
) {
    public static final String JOINED = "PARTICIPANT_JOINED";
    public static final String LEFT = "PARTICIPANT_LEFT";

    public static RequestParticipantChangeDto joined(UUID activityRequestId, UUID userId) {
        return new RequestParticipantChangeDto(JOINED, UUID.randomUUID(), activityRequestId, userId);
    }

    public static RequestParticipantChangeDto left(UUID activityRequestId, UUID userId) {
        return new RequestParticipantChangeDto(LEFT, UUID.randomUUID(), activityRequestId, userId);
    }
}
