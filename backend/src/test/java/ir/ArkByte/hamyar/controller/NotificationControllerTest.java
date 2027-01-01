package ir.ArkByte.hamyar.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
    @DisplayName("3.3.1 the feed returns the page envelope and forwards the pageable")
    void feedReturnsPage() throws Exception {
        when(notificationService.feed(eq(USER_ID), anyBoolean(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/notifications").with(as(RoleName.PATIENT))
                        .param("unreadOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationService).feed(eq(USER_ID), eq(true), captor.capture());
        Pageable pageable = captor.getValue();
        assertEquals(0, pageable.getPageNumber());
        assertEquals(20, pageable.getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt")), pageable.getSort());
    }

    @Test
    @DisplayName("3.3.1 the feed forwards the requested page and size")
    void feedForwardsPageAndSize() throws Exception {
        when(notificationService.feed(eq(USER_ID), anyBoolean(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 2, 5, 12, 3));

        mockMvc.perform(get("/notifications").with(as(RoleName.PATIENT))
                        .param("page", "2")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(12))
                .andExpect(jsonPath("$.totalPages").value(3));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationService).feed(eq(USER_ID), eq(false), captor.capture());
        assertEquals(2, captor.getValue().getPageNumber());
        assertEquals(5, captor.getValue().getPageSize());
    }

    @Test
    @DisplayName("3.3.2 marking one notification read is delegated")
    void markReadIsDelegated() throws Exception {
        when(notificationService.markRead(USER_ID, 7L)).thenReturn(null);

        mockMvc.perform(patch("/notifications/7/read").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk());
        verify(notificationService).markRead(USER_ID, 7L);
    }

    @Test
    @DisplayName("3.3.2 an unknown notification is 404 RES-001")
    void unknownNotificationIsNotFound() throws Exception {
        when(notificationService.markRead(USER_ID, 99L))
                .thenThrow(new ResourceNotFoundException("اعلان یافت نشد"));

        mockMvc.perform(patch("/notifications/99/read").with(as(RoleName.PATIENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("3.3.3 read-all returns 204")
    void readAllReturnsNoContent() throws Exception {
        mockMvc.perform(post("/notifications/read-all").with(as(RoleName.PATIENT)))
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
