package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.user.api.UserController;
import ir.ArkByte.hamyar.user.api.dto.UserProfileResponse;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.service.UserService;

/** HTTP contract of the account endpoints (2.1.5-2.1.8, 3.1.2-3.1.3). */
@WebMvcTest(UserController.class)
class UserControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    @DisplayName("2.1.5 the own profile is returned without the national id")
    void profileIsReturned() throws Exception {
        when(userService.profile(USER_ID)).thenReturn(new UserProfileResponse(USER_ID,
                RoleName.PATIENT, "ali@example.com", "علی رضایی", "09121234567",
                LocalDate.of(1990, 1, 1), Instant.parse("2026-01-01T08:00:00Z")));

        mockMvc.perform(get("/users/me").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ali@example.com"))
                .andExpect(jsonPath("$.nationalId").doesNotExist());
    }

    @Test
    @DisplayName("2.1.5 an anonymous call is 401 AUTH-002")
    void profileRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("2.1.6 an invalid body maps to 422 VAL-010")
    void invalidProfileUpdateIsRejected() throws Exception {
        mockMvc.perform(put("/users/me").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\",\"phone\":\"123\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));
    }

    @Test
    @DisplayName("2.1.6 a doctor cannot update the own profile through PUT /users/me: 403 AUTH-011")
    void doctorProfileUpdateIsForbidden() throws Exception {
        when(userService.updateProfile(anyLong(), any()))
                .thenThrow(new ForbiddenOperationException("profile is immutable"));

        mockMvc.perform(put("/users/me").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"نام جدید\",\"phone\":\"09121111111\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("3.1.2 changing the password returns 204")
    void passwordChangeReturnsNoContent() throws Exception {
        mockMvc.perform(put("/users/me/password").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Secret1234\",\"newPassword\":\"Secret5678\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("3.1.3 deleting the account returns 204 and delegates the caller id")
    void deleteAccountReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/users/me").with(as(RoleName.PATIENT)))
                .andExpect(status().isNoContent());

        org.mockito.Mockito.verify(userService).deleteAccount(anyLong());
        org.mockito.Mockito.verifyNoMoreInteractions(userService);
    }

    @Test
    @DisplayName("4.3.1 the data export is served to its owner")
    void dataExportIsServed() throws Exception {
        when(userService.dataExport(anyLong())).thenReturn(null);

        mockMvc.perform(get("/users/me/data-export").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(userService).dataExport(USER_ID);
    }
}
