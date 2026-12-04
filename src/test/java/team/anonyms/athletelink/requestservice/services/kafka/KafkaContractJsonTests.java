package team.anonyms.athletelink.requestservice.services.kafka;

import org.junit.jupiter.api.Test;
import team.anonyms.athletelink.requestservice.dto.kafka.ActivityRequestStartedDto;
import team.anonyms.athletelink.requestservice.dto.kafka.RequestParticipantChangeDto;
import team.anonyms.athletelink.requestservice.dto.kafka.RequestStatusChangedDto;
import team.anonyms.athletelink.requestservice.enums.ParticipantRole;
import team.anonyms.athletelink.requestservice.enums.RequestStatus;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KafkaContractJsonTests {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void startSnapshotContainsParticipantsAndSportName() throws Exception {
        var event = new ActivityRequestStartedDto(UUID.randomUUID(), UUID.randomUUID(),
                "Футбол", 3, UUID.randomUUID(), List.of(
                new ActivityRequestStartedDto.Participant(UUID.randomUUID(),
                        UUID.randomUUID(), ParticipantRole.ORGANIZER)));
        assertEquals(event, mapper.readValue(mapper.writeValueAsString(event), ActivityRequestStartedDto.class));
    }

    @Test
    void participantChangeHasTheFieldsChatServiceReads() throws Exception {
        UUID requestId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        var joined = mapper.readTree(mapper.writeValueAsString(RequestParticipantChangeDto.joined(requestId, userId)));
        assertEquals("PARTICIPANT_JOINED", joined.path("type").asText());
        assertEquals(requestId.toString(), joined.path("activityRequestId").asText());
        assertEquals(userId.toString(), joined.path("userId").asText());
        assertEquals("PARTICIPANT_LEFT", mapper.readTree(mapper.writeValueAsString(
                RequestParticipantChangeDto.left(requestId, userId))).path("type").asText());
    }

    @Test
    void replyContractsRoundTrip() throws Exception {
        var status = new RequestStatusChangedDto(RequestStatusChangedDto.TYPE,
                UUID.randomUUID(), UUID.randomUUID(), RequestStatus.COMPLETED);
        assertEquals(status, mapper.readValue(mapper.writeValueAsString(status), RequestStatusChangedDto.class));
    }
}
