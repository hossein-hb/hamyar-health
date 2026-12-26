package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.api.FallbackLinkController;
import ir.ArkByte.hamyar.appointment.api.dto.FallbackLinkResponse;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.video.service.FallbackLinkService;

/** HTTP contract of the shared fallback link endpoints. */
@WebMvcTest(FallbackLinkController.class)
class FallbackLinkControllerTest extends WebMvcTestSupport {

    private static final String URL = "https://meet.google.com/abc-defg-hij";
    private static final Instant EXPIRES_AT = Instant.parse("2026-11-12T09:00:00Z");
    private static final String BODY = "{\"url\":\"" + URL + "\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FallbackLinkService fallbackLinkService;

    private FallbackLinkResponse response() {
        return new FallbackLinkResponse(501L, URL, EXPIRES_AT);
    }

    @Test
    @DisplayName("GET with a doctor token returns the stored link, expiration and no-cache headers")
    void getWithDoctorToken() throws Exception {
        when(fallbackLinkService.getFallbackLink(501L, USER_ID)).thenReturn(response());

        mockMvc.perform(get("/appointments/501/session/fallback-link")
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(jsonPath("$.appointmentId").value(501))
                .andExpect(jsonPath("$.url").value(URL))
                .andExpect(jsonPath("$.expiresAt").value("2026-11-12T09:00:00Z"));
    }

    @Test
    @DisplayName("GET with a patient token returns the same link")
    void getWithPatientToken() throws Exception {
        when(fallbackLinkService.getFallbackLink(501L, USER_ID)).thenReturn(response());

        mockMvc.perform(get("/appointments/501/session/fallback-link")
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(jsonPath("$.url").value(URL))
                .andExpect(jsonPath("$.expiresAt").value("2026-11-12T09:00:00Z"));
    }

    @Test
    @DisplayName("GET with an unrelated user maps the service 404 RES-001")
    void getWithUnrelatedUser() throws Exception {
        when(fallbackLinkService.getFallbackLink(501L, USER_ID))
                .thenThrow(new ResourceNotFoundException("نوبت یافت نشد"));

        mockMvc.perform(get("/appointments/501/session/fallback-link")
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("GET without authentication is 401 AUTH-002")
    void getWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/appointments/501/session/fallback-link"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("GET maps an expired or in-person link to 422 BIZ-010")
    void getExpiredOrInPersonLink() throws Exception {
        when(fallbackLinkService.getFallbackLink(501L, USER_ID))
                .thenThrow(new BusinessRuleViolationException("لینک منقضی شده است"));

        mockMvc.perform(get("/appointments/501/session/fallback-link")
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BIZ-010"));
    }

    @Test
    @DisplayName("PUT with a doctor token stores the link and returns the JSON response with no-cache headers")
    void putWithDoctorToken() throws Exception {
        when(fallbackLinkService.submitFallbackLink(501L, USER_ID, URL)).thenReturn(response());

        mockMvc.perform(put("/appointments/501/session/fallback-link")
                        .with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(jsonPath("$.appointmentId").value(501))
                .andExpect(jsonPath("$.url").value(URL))
                .andExpect(jsonPath("$.expiresAt").value("2026-11-12T09:00:00Z"));

        verify(fallbackLinkService).submitFallbackLink(501L, USER_ID, URL);
    }

    @Test
    @DisplayName("PUT with a patient token is 403 AUTH-011")
    void putWithPatientToken() throws Exception {
        mockMvc.perform(put("/appointments/501/session/fallback-link")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(fallbackLinkService, org.mockito.Mockito.never())
                .submitFallbackLink(eq(501L), eq(USER_ID), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("PUT without authentication is 401 AUTH-002")
    void putWithoutAuthentication() throws Exception {
        mockMvc.perform(put("/appointments/501/session/fallback-link")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("PUT with an invalid URL maps the service 422 VAL-010 on field url")
    void putWithInvalidUrl() throws Exception {
        when(fallbackLinkService.submitFallbackLink(501L, USER_ID, URL))
                .thenThrow(new FieldValidationException("url", "نشانی جلسه باید یک لینک معتبر Google Meet باشد"));

        mockMvc.perform(put("/appointments/501/session/fallback-link")
                        .with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("url"));
    }

    @Test
    @DisplayName("PUT with a missing URL fails bean validation with 422 VAL-010")
    void putWithMissingUrl() throws Exception {
        mockMvc.perform(put("/appointments/501/session/fallback-link")
                        .with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("url"));
    }

    @Test
    @DisplayName("PUT conflict maps to 409 BIZ-004")
    void putConflict() throws Exception {
        when(fallbackLinkService.submitFallbackLink(501L, USER_ID, URL))
                .thenThrow(ConflictException.invalidState("لینک معتبر دیگری وجود دارد"));

        mockMvc.perform(put("/appointments/501/session/fallback-link")
                        .with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));
    }

    @Test
    @DisplayName("PUT missing session maps to 404 RES-001")
    void putMissingSession() throws Exception {
        when(fallbackLinkService.submitFallbackLink(501L, USER_ID, URL))
                .thenThrow(new ResourceNotFoundException("جلسه این نوبت یافت نشد"));

        mockMvc.perform(put("/appointments/501/session/fallback-link")
                        .with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }
}
