package team.anonyms.athletelink.requestservice.dto.kafka;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Auth Service's users.to.update event; it always carries the user's current email. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserToUpdate(
        UUID userId,
        String email
) {
}
