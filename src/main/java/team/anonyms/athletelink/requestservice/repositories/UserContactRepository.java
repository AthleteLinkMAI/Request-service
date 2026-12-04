package team.anonyms.athletelink.requestservice.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import team.anonyms.athletelink.requestservice.entities.UserContact;

import java.util.UUID;

public interface UserContactRepository extends JpaRepository<UserContact, UUID> {
}
