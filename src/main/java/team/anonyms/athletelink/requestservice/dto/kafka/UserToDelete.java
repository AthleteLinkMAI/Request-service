package team.anonyms.athletelink.requestservice.dto.kafka;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Auth Service's users.to.delete event. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserToDelete(
        UUID userId
) {
}
