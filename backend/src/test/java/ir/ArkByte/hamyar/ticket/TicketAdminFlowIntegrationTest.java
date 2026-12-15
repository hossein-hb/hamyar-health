package ir.ArkByte.hamyar.ticket;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.security.ActiveUserDirectory;
import ir.ArkByte.hamyar.notification.domain.Notification;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.repository.NotificationRepository;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;

/**
 * Full ticket handling journey over the real HTTP stack, security chain, services and database:
 * user creates a ticket, admin lists and reviews it, replies, resolves it, and the user sees the
 * final status and admin replies without any administrator identity.
 */
@SpringBootTest(properties = {
        "hamyar.payment.mock.enabled=true",
        "hamyar.reminder.dispatch-initial-delay-ms=3600000",
        "hamyar.reminder.dispatch-interval-ms=3600000"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TicketAdminFlowIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-15T09:00:00Z");
    private static final String CSRF = "integration-csrf-token";
    private static final String TOKEN_PATIENT = "integration-patient-token";
    private static final String TOKEN_ADMIN = "integration-admin-token";

    @Autowired private MockMvc mockMvc;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private NotificationRepository notificationRepository;

    @MockitoBean private JwtAccessTokenIssuer accessTokenIssuer;
    @MockitoBean private AccessTokenStore accessTokenStore;
    @MockitoBean private ActiveUserDirectory activeUserDirectory;
    @MockitoBean private Clock clock;

    private User patient;
    private User admin;

    @BeforeEach
    void setUp() {
        lenient().when(clock.instant()).thenReturn(NOW);
        lenient().when(accessTokenStore.isActive(anyString())).thenReturn(true);
        lenient().when(activeUserDirectory.isActive(any())).thenReturn(true);
        lenient().when(activeUserDirectory.isActive((Long) any())).thenReturn(true);

        Role patientRole = roleRepository.findByName(RoleName.PATIENT)
                .orElseGet(() -> roleRepository.save(new Role((short) 1, RoleName.PATIENT)));
        Role adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseGet(() -> roleRepository.save(new Role((short) 4, RoleName.ADMIN)));

        String suffix = Long.toString(System.nanoTime());
        patient = new User("flow-patient-" + suffix + "@example.com", "$2a$10$hash",
                "سارا محمدی", "0012345601", patientRole);
        patient.setPhone("09121234567");
        patient.setPasswordChangedAt(NOW);
        patient = userRepository.save(patient);

        admin = new User("flow-admin-" + suffix + "@example.com", "$2a$10$hash",
                "مدیر پشتیبانی", "0012345602", adminRole);
        admin.setPhone("09120000000");
        admin.setPasswordChangedAt(NOW);
        admin = userRepository.save(admin);

        lenient().when(accessTokenIssuer.verify(eq(TOKEN_PATIENT), any()))
                .thenReturn(Optional.of(new JwtAccessTokenIssuer.TokenClaims(patient.getId(),
                        RoleName.PATIENT, NOW.plusSeconds(900))));
        lenient().when(accessTokenIssuer.verify(eq(TOKEN_ADMIN), any()))
                .thenReturn(Optional.of(new JwtAccessTokenIssuer.TokenClaims(admin.getId(),
                        RoleName.ADMIN, NOW.plusSeconds(900))));
    }

    @Test
    @DisplayName("patient ticket is reviewed, answered, resolved and visible to the patient without admin identity")
    void fullTicketJourney() throws Exception {
        // 1. Patient opens a ticket.
        MvcResult created = mockMvc.perform(as(post("/tickets"), TOKEN_PATIENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"OTHER","issueType":"OTHER","subject":"مشکل ثبت نوبت",
                                 "description":"مبلغ از حساب کم شد ولی نوبت ثبت نشد."}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        long ticketId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id"))
                .longValue();

        // 2. Admin sees the ticket in the filtered list.
        mockMvc.perform(as(get("/admin/tickets").param("q", String.valueOf(ticketId)), TOKEN_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(ticketId))
                .andExpect(jsonPath("$.content[0].status").value("OPEN"))
                .andExpect(jsonPath("$.content[0].requester.id").value(patient.getId()));

        // 3. Admin moves it to IN_REVIEW; the current admin becomes assignee.
        mockMvc.perform(as(patch("/admin/tickets/" + ticketId + "/status"), TOKEN_ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"IN_REVIEW","note":"در حال بررسی هستیم."}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_REVIEW"))
                .andExpect(jsonPath("$.assignedTo.id").value(admin.getId()));

        // 4. Admin replies (201).
        mockMvc.perform(as(post("/admin/tickets/" + ticketId + "/messages"), TOKEN_ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"موضوع بررسی شد و نتیجه اعلام می‌شود."}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("موضوع بررسی شد و نتیجه اعلام می‌شود."))
                .andExpect(jsonPath("$.senderName").value("مدیر پشتیبانی"))
                .andExpect(jsonPath("$.senderRole").value("ADMIN"));

        // 5. Admin resolves it with the mandatory note.
        mockMvc.perform(as(patch("/admin/tickets/" + ticketId + "/status"), TOKEN_ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"RESOLVED","note":"مشکل برطرف شد و نوبت ثبت گردید."}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt").exists())
                .andExpect(jsonPath("$.messageCount").value(3));

        // 6. Patient sees the final status, all admin messages and no admin personal data.
        MvcResult userView = mockMvc.perform(as(get("/tickets/" + ticketId), TOKEN_PATIENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt").exists())
                .andExpect(jsonPath("$.messageCount").value(3))
                .andExpect(jsonPath("$.messages[*].message", hasItem("در حال بررسی هستیم.")))
                .andExpect(jsonPath("$.messages[*].message", hasItem("موضوع بررسی شد و نتیجه اعلام می‌شود.")))
                .andExpect(jsonPath("$.messages[*].message", hasItem("مشکل برطرف شد و نوبت ثبت گردید.")))
                .andExpect(jsonPath("$.messages[0].senderLabel").value("پشتیبان همیار"))
                .andReturn();

        String body = userView.getResponse().getContentAsString();
        assertFalse(body.contains(admin.getFullName()), "admin name must not leak to user response");
        assertFalse(body.contains(admin.getEmail()), "admin email must not leak to user response");
        assertFalse(body.contains(admin.getPhone()), "admin phone must not leak to user response");

        // 7. Admin changes priority on the closed ticket now fails with 409 BIZ-004.
        mockMvc.perform(as(patch("/admin/tickets/" + ticketId + "/priority"), TOKEN_ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"priority":"HIGH"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));

        // 8. Notifications were recorded for the requester with the ticket entity reference.
        List<Notification> notifications =
                notificationRepository.findByUserIdOrderByCreatedAtDesc(patient.getId());
        assertEquals(3, notifications.size());
        for (Notification notification : notifications) {
            assertEquals(NotificationType.TICKET_UPDATED, notification.getNotificationType());
            assertEquals(NotificationEntityType.TICKET, notification.getEntityType());
            assertEquals(ticketId, notification.getEntityId());
            assertTrue(notification.getBody().contains("#" + ticketId));
        }
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String token) {
        return builder.header("Authorization", "Bearer " + token)
                .header("X-XSRF-TOKEN", CSRF)
                .cookie(new Cookie("XSRF-TOKEN", CSRF));
    }
}
