package team.anonyms.athletelink.requestservice.scheduling;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import team.anonyms.athletelink.requestservice.dto.kafka.NotificationMessage;
import team.anonyms.athletelink.requestservice.entities.ActivityRequest;
import team.anonyms.athletelink.requestservice.entities.UserContact;
import team.anonyms.athletelink.requestservice.enums.RequestStatus;
import team.anonyms.athletelink.requestservice.repositories.ActivityRequestRepository;
import team.anonyms.athletelink.requestservice.repositories.UserContactRepository;
import team.anonyms.athletelink.requestservice.services.kafka.KafkaProducerService;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ActivityRequestExpirationServiceTests {
    private static final String ORGANIZER_EMAIL = "organizer@example.com";

    @Mock ActivityRequestRepository repository;
    @Mock KafkaProducerService producer;
    @Mock UserContactRepository contacts;

    ActivityRequestExpirationService service;
    UUID requestId;
    Instant eventDate;
    ActivityRequest request;

    @BeforeEach
    void setUp() {
        service = new ActivityRequestExpirationService(repository, producer, contacts);
        requestId = UUID.randomUUID();
        eventDate = Instant.parse("2026-10-26T10:00:00Z");
        request = ActivityRequest.builder()
                .id(requestId)
                .title("Football")
                .organizerId(UUID.randomUUID())
                .eventDate(eventDate)
                .status(RequestStatus.PLANNED)
                .build();
        lenient().when(repository.findByIdForUpdate(requestId)).thenReturn(Optional.of(request));
        lenient().when(contacts.findById(request.getOrganizerId()))
                .thenReturn(Optional.of(new UserContact(request.getOrganizerId(), ORGANIZER_EMAIL)));
    }

    @Test
    void noReminderBeforeOneHour() {
        service.processDueRequest(requestId, eventDate.plus(Duration.ofHours(1)).minusNanos(1));
        verifyNoInteractions(producer);
        verify(repository, never()).delete(any());
    }

    @Test
    void oneHourReminderIsEmailedToOrganizerOnce() {
        Instant now = eventDate.plus(Duration.ofHours(1));
        service.processDueRequest(requestId, now);
        service.processDueRequest(requestId, now.plusSeconds(1));

        NotificationMessage email = sentEmail();
        assertEquals(NotificationMessage.NotificationType.EMAIL, email.notificationType());
        assertEquals(ORGANIZER_EMAIL, email.notificationAddress());
        assertEquals(ActivityRequestExpirationService.Reminder.ONE_HOUR_OVERDUE.subject, email.subject());
        assertTrue(email.text().contains("\"Football\""));
        assertTrue(email.text().contains("26 October 2026, 10:00 UTC"));
        assertEquals(now, request.getFirstReminderEnqueuedAt());
        assertNull(request.getSecondReminderEnqueuedAt());
    }

    @Test
    void secondReminderIsEmailedAtOneDay() {
        request.setFirstReminderEnqueuedAt(eventDate.plus(Duration.ofHours(1)));
        Instant now = eventDate.plus(Duration.ofDays(1));

        service.processDueRequest(requestId, now);

        assertEquals(ActivityRequestExpirationService.Reminder.ONE_DAY_OVERDUE.subject, sentEmail().subject());
        assertEquals(now, request.getSecondReminderEnqueuedAt());
        verify(repository, never()).delete(any());
    }

    @Test
    void expiryDeletesOnlyPlannedRequestAndEmailsFinalNotice() {
        service.processDueRequest(requestId, eventDate.plus(Duration.ofDays(2)));

        var order = inOrder(producer, repository);
        order.verify(producer).cancelUnpublishedRequestNotifications(requestId);
        ArgumentCaptor<NotificationMessage> email = ArgumentCaptor.forClass(NotificationMessage.class);
        order.verify(producer).enqueueNotification(eq(requestId), email.capture());
        order.verify(repository).delete(request);
        assertEquals(ActivityRequestExpirationService.Reminder.EXPIRED.subject, email.getValue().subject());
        assertNull(request.getFirstReminderEnqueuedAt());
    }

    @Test
    void unknownOrganizerEmailSkipsReminderWithoutRetrying() {
        when(contacts.findById(request.getOrganizerId())).thenReturn(Optional.empty());
        Instant now = eventDate.plus(Duration.ofHours(1));

        service.processDueRequest(requestId, now);

        verify(producer, never()).enqueueNotification(any(), any());
        assertEquals(now, request.getFirstReminderEnqueuedAt());
    }

    @Test
    void activeRequestIsLeftAlone() {
        request.setStatus(RequestStatus.ACTIVE);
        service.processDueRequest(requestId, eventDate.plus(Duration.ofDays(3)));
        verifyNoInteractions(producer);
        verify(repository, never()).delete(any());
    }

    private NotificationMessage sentEmail() {
        ArgumentCaptor<NotificationMessage> email = ArgumentCaptor.forClass(NotificationMessage.class);
        verify(producer).enqueueNotification(eq(requestId), email.capture());
        return email.getValue();
    }
}
