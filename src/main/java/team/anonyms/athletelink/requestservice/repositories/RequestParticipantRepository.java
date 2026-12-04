package team.anonyms.athletelink.requestservice.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import team.anonyms.athletelink.requestservice.entities.RequestParticipant;
import team.anonyms.athletelink.requestservice.enums.ParticipantStatus;

import java.util.Optional;
import java.util.UUID;
import java.util.List;

public interface RequestParticipantRepository extends JpaRepository<RequestParticipant, UUID> {
    
    Optional<RequestParticipant> findByActivityRequestIdAndUserId(UUID requestId, UUID userId);
    
    long countByActivityRequestIdAndStatus(UUID requestId, ParticipantStatus status);

    List<RequestParticipant> findAllByActivityRequestId(UUID requestId);

    List<RequestParticipant> findAllByActivityRequestIdAndStatus(
            UUID requestId,
            ParticipantStatus status
    );

    /** IDs only: managed participants of a request deleted in the same transaction would be updated to a null request. */
    @Query("SELECT p.activityRequest.id FROM RequestParticipant p WHERE p.userId = :userId AND p.status = :status")
    List<UUID> findRequestIdsByUserIdAndStatus(@Param("userId") UUID userId, @Param("status") ParticipantStatus status);

    void deleteAllByUserId(UUID userId);

    void deleteAllByActivityRequestIdAndStatus(UUID requestId, ParticipantStatus status);
}
