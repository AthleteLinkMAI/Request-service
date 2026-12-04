package team.anonyms.athletelink.requestservice.services.kafka;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import team.anonyms.athletelink.requestservice.dto.kafka.RequestStatusChangedDto;
import team.anonyms.athletelink.requestservice.entities.UserContact;
import team.anonyms.athletelink.requestservice.enums.RequestStatus;
import team.anonyms.athletelink.requestservice.repositories.UserContactRepository;
import team.anonyms.athletelink.requestservice.services.ActivityRequestService;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class KafkaConsumerServiceTests {
    @Mock ActivityRequestService service;
    @Mock UserContactRepository contacts;

    private final ObjectMapper json = new ObjectMapper();
    private KafkaConsumerService consumer;

    @BeforeEach
    void setUp() {
        consumer = new KafkaConsumerService(service, contacts, json);
    }

    @Test
    void createdUserEmailIsKeptForReminders() {
        UUID userId = UUID.randomUUID();
        // the full Auth Service payload, of which Request Service keeps only the email
        consumer.receiveUserToCreate("""
                {"userId":"%s","role":"USER","nickname":"runner","name":null,"surname":null,
                 "birthdate":"2000-01-01","registrationDate":"2026-12-04","email":"runner@example.com",
                 "isVerified":false,"isBanned":false}
                """.formatted(userId));

        assertEquals("runner@example.com", savedContact(userId).getEmail());
        verifyNoInteractions(service);
    }

    @Test
    void updatedUserEmailReplacesTheOldOne() {
        UUID userId = UUID.randomUUID();
        consumer.receiveUserToUpdate("""
                {"userId":"%s","role":"USER","email":"new@example.com","isVerified":true,"isBanned":false}
                """.formatted(userId));

        assertEquals("new@example.com", savedContact(userId).getEmail());
    }

    @Test
    void deletedUserFromAuthServiceIsRemoved() {
        UUID userId = UUID.randomUUID();
        consumer.receiveUserToDelete("{\"userId\":\"" + userId + "\"}");
        verify(service).removeDeletedUser(userId);
        verify(contacts).deleteById(userId);
    }

    @Test
    void deletionWithoutUserIdIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> consumer.receiveUserToDelete("{}"));
        verifyNoInteractions(service, contacts);
    }

    @Test
    void completionIsRoutedByType() throws Exception {
        var reply = new RequestStatusChangedDto(RequestStatusChangedDto.TYPE,
                UUID.randomUUID(), UUID.randomUUID(), RequestStatus.COMPLETED);
        consumer.receiveGameReply(json.writeValueAsString(reply));
        verify(service).applyGameStatus(reply);
    }

    @Test
    void malformedReplyCannotChangeState() {
        assertThrows(IllegalArgumentException.class, () -> consumer.receiveGameReply("{"));
        verifyNoInteractions(service);
    }

    private UserContact savedContact(UUID userId) {
        ArgumentCaptor<UserContact> contact = ArgumentCaptor.forClass(UserContact.class);
        verify(contacts).save(contact.capture());
        assertEquals(userId, contact.getValue().getUserId());
        return contact.getValue();
    }
}
