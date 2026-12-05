package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.notification.api.NotificationController;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the notification feed (3.3.1-3.3.3). */
@WebMvcTest(NotificationController.class)
class NotificationControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;

    @Test
    @DisplayName("3.3.1 the feed returns the page envelope")
    void feedReturnsPage() throws Exception {
        when(notificationService.feed(eq(USER_ID), anyBoolean(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/notifications").with(as(RoleName.PATIENT))
                        .param("unreadOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0));
    }

    @Test
    @DisplayName("3.3.2 marking one notification read is delegated")
    void markReadIsDelegated() throws Exception {
        when(notificationService.markRead(USER_ID, 7L)).thenReturn(null);

        mockMvc.perform(patch("/notifications/7/read").with(as(RoleName.PATIENT)).with(csrfToken()))
                .andExpect(status().isOk());
        verify(notificationService).markRead(USER_ID, 7L);
    }

    @Test
    @DisplayName("3.3.2 an unknown notification is 404 RES-001")
    void unknownNotificationIsNotFound() throws Exception {
        when(notificationService.markRead(USER_ID, 99L))
                .thenThrow(new ResourceNotFoundException("اعلان یافت نشد"));

        mockMvc.perform(patch("/notifications/99/read").with(as(RoleName.PATIENT)).with(csrfToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("3.3.3 read-all returns 204")
    void readAllReturnsNoContent() throws Exception {
        mockMvc.perform(post("/notifications/read-all").with(as(RoleName.PATIENT)).with(csrfToken()))
                .andExpect(status().isNoContent());
        verify(notificationService).markAllRead(USER_ID);
    }

    @Test
    @DisplayName("3.3.1 an anonymous feed request is 401")
    void feedRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/notifications"))
                .andExpect(status().isUnauthorized());
    }
}
