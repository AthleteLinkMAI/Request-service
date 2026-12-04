package team.anonyms.athletelink.requestservice.dto.kafka;

/** Notification Service's notification.messages contract, the same one Auth Service sends. */
public record NotificationMessage(
        NotificationType notificationType,
        String notificationAddress,
        String subject,
        String text
) {
    public enum NotificationType {
        EMAIL
    }

    public static NotificationMessage email(String address, String subject, String text) {
        return new NotificationMessage(NotificationType.EMAIL, address, subject, text);
    }
}
