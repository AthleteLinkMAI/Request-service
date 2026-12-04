package team.anonyms.athletelink.requestservice.entities;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** A user's email from Auth Service, used to address reminders to organizers. */
@Entity
@Table(name = "user_contacts")
@Getter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserContact {
    @Id
    private UUID userId;

    private String email;
}
