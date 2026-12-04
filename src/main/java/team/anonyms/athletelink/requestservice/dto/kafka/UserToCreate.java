package team.anonyms.athletelink.requestservice.dto.kafka;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Auth Service's users.to.create event; Request Service keeps only the email, to notify organizers. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserToCreate(
        UUID userId,
        String email
) {
}
