package team.anonyms.athletelink.requestservice.scheduling;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import team.anonyms.athletelink.requestservice.dto.kafka.NotificationMessage;
import team.anonyms.athletelink.requestservice.entities.ActivityRequest;
import team.anonyms.athletelink.requestservice.entities.UserContact;
import team.anonyms.athletelink.requestservice.enums.RequestStatus;
import team.anonyms.athletelink.requestservice.repositories.ActivityRequestRepository;
import team.anonyms.athletelink.requestservice.repositories.UserContactRepository;
import team.anonyms.athletelink.requestservice.services.kafka.KafkaProducerService;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityRequestExpirationService {
    private static final DateTimeFormatter EVENT_DATE = DateTimeFormatter
            .ofPattern("d MMMM yyyy, HH:mm 'UTC'", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);

    private final ActivityRequestRepository activityRequestRepository;
    private final KafkaProducerService kafkaProducerService;
    private final UserContactRepository userContactRepository;

    @Transactional
    public void processDueRequest(UUID requestId, Instant now) {
        var found = activityRequestRepository.findByIdForUpdate(requestId);
        if (found.isEmpty()) {
            return;
        }
        ActivityRequest request = found.get();
        if (request.getStatus() != RequestStatus.PLANNED) {
            return;
        }

        Instant eventDate = request.getEventDate();
        if (!eventDate.plus(Duration.ofDays(2)).isAfter(now)) {
            kafkaProducerService.cancelUnpublishedRequestNotifications(requestId);
            notifyOrganizer(request, Reminder.EXPIRED);
            activityRequestRepository.delete(request);
            return;
        }

        if (!eventDate.plus(Duration.ofHours(1)).isAfter(now)
                && request.getFirstReminderEnqueuedAt() == null) {
            notifyOrganizer(request, Reminder.ONE_HOUR_OVERDUE);
            request.setFirstReminderEnqueuedAt(now);
        }
        if (!eventDate.plus(Duration.ofDays(1)).isAfter(now)
                && request.getSecondReminderEnqueuedAt() == null) {
            notifyOrganizer(request, Reminder.ONE_DAY_OVERDUE);
            request.setSecondReminderEnqueuedAt(now);
        }
    }

    /** Emails the organizer through Notification Service; a reminder is marked sent either way. */
    private void notifyOrganizer(ActivityRequest request, Reminder reminder) {
        Optional<UserContact> organizer = userContactRepository.findById(request.getOrganizerId());
        if (organizer.isEmpty()) {
            // users registered before Request Service kept emails become known with their next update
            log.atWarn()
                    .setMessage("Organizer email is unknown, reminder skipped")
                    .addKeyValue("requestId", request.getId())
                    .addKeyValue("reminder", reminder)
                    .log();
            return;
        }
        kafkaProducerService.enqueueNotification(request.getId(), NotificationMessage.email(
                organizer.get().getEmail(),
                reminder.subject,
                reminder.text.formatted(request.getTitle(), EVENT_DATE.format(request.getEventDate()))));
    }

    enum Reminder {
        ONE_HOUR_OVERDUE("Your activity has not started",
                "Your activity \"%s\" was planned for %s, but it has not been started yet. "
                        + "Start or cancel it on AthleteLink."),
        ONE_DAY_OVERDUE("Your activity is a day overdue",
                "Your activity \"%s\" was planned for %s and has still not been started. "
                        + "It will be deleted if it is not started within two days of that time."),
        EXPIRED("Your activity was deleted",
                "Your activity \"%s\" planned for %s was not started within two days and has been deleted.");

        final String subject;
        final String text;

        Reminder(String subject, String text) {
            this.subject = subject;
            this.text = text;
        }
    }
}
