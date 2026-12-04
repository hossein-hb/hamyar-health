package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.domain.Notification;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.mapper.NotificationMapper;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class NotificationMapperTest {

    private final NotificationMapper mapper = new NotificationMapper();
    private final User user = TestFixtures.user(42L, RoleName.PATIENT);

    @Test
    void notificationResponseIsFullyPopulated() {
        Notification notification = TestFixtures.notification(3L, user);

        NotificationResponse response = mapper.toResponse(notification);

        assertEquals(3L, response.id());
        assertEquals(NotificationType.APPOINTMENT_BOOKED, response.type());
        assertTrue(response.isRead());
        assertNotNull(response.createdAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(NotificationMapper.class);
    }
}
