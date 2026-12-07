package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.doctor.api.AvailabilitySlotController;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotQueryParams;
import ir.ArkByte.hamyar.doctor.api.dto.SlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.service.AvailabilitySlotService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the slot endpoints (3.4.4-3.4.5, 3.4.9-3.4.13). */
@WebMvcTest(AvailabilitySlotController.class)
class AvailabilitySlotControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AvailabilitySlotService slotService;

    /** A window in the real future: the request carries @Future, which reads the system clock. */
    private DoctorSlotResponse slot() {
        return new DoctorSlotResponse(5L, start(), start().plusSeconds(1800), SlotSessionType.VIRTUAL,
                null, true, "https://meet.jit.si/hamyar-abc", true, null);
    }

    private static Instant start() {
        return Instant.now().plusSeconds(86_400);
    }

    private static String body() {
        return "{\"startAt\":\"" + start() + "\",\"endAt\":\"" + start().plusSeconds(1800)
                + "\",\"sessionType\":\"VIRTUAL\"}";
    }

    @Test
    @DisplayName("3.4.9 a doctor publishes a slot and gets 201")
    void createSlotReturnsCreated() throws Exception {
        when(slotService.create(eq(USER_ID), any())).thenReturn(slot());

        mockMvc.perform(post("/doctors/me/slots").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.meetingUrl").exists());
    }

    @Test
    @DisplayName("3.4.9 publishing is DOCTOR-only: a patient gets 403 AUTH-011")
    void patientCannotPublishSlots() throws Exception {
        mockMvc.perform(post("/doctors/me/slots").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("3.4.9 an incomplete slot body is 422")
    void invalidSlotBodyIsRejected() throws Exception {
        mockMvc.perform(post("/doctors/me/slots").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));
    }

    @Test
    @DisplayName("3.4.9 an anonymous publish is 401")
    void anonymousPublishIsRejected() throws Exception {
        mockMvc.perform(post("/doctors/me/slots").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("3.4.4 the public slot list needs no token")
    void publicSlotsAreOpen() throws Exception {
        SlotResponse publicSlot = new SlotResponse(5L, Instant.parse("2026-11-12T09:00:00Z"),
                Instant.parse("2026-11-12T09:30:00Z"), SlotSessionType.VIRTUAL, null, true,
                SlotStatus.AVAILABLE);
        when(slotService.listPublicSlots(eq(12L), any(SlotQueryParams.class), eq(false)))
                .thenReturn(List.of(publicSlot));

        mockMvc.perform(get("/doctors/12/slots"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].isBookable").value(true))
                .andExpect(jsonPath("$[0].meetingUrl").doesNotExist());
    }

    @Test
    @DisplayName("3.4.4 includeUnavailable asks for the non-bookable windows too")
    void publicSlotsCanIncludeUnavailableWindows() throws Exception {
        SlotResponse booked = new SlotResponse(6L, Instant.parse("2026-11-12T10:00:00Z"),
                Instant.parse("2026-11-12T10:30:00Z"), SlotSessionType.VIRTUAL, null, false,
                SlotStatus.BOOKED);
        when(slotService.listPublicSlots(eq(12L), any(SlotQueryParams.class), eq(true)))
                .thenReturn(List.of(booked));

        mockMvc.perform(get("/doctors/12/slots").param("includeUnavailable", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("BOOKED"))
                .andExpect(jsonPath("$[0].isBookable").value(false));
    }

    @Test
    @DisplayName("3.4.11 the onlyOpen flag is accepted as a separate parameter")
    void ownSlotsAcceptOnlyOpen() throws Exception {
        when(slotService.listOwnSlots(eq(USER_ID), any(SlotQueryParams.class), eq(true)))
                .thenReturn(List.of(slot()));

        mockMvc.perform(get("/doctors/me/slots").with(as(RoleName.DOCTOR)).param("onlyOpen", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].isOpen").value(true));
    }

    @Test
    @DisplayName("3.4.13 a slot with appointments cannot be deleted (409 BIZ-004)")
    void deletingBookedSlotConflicts() throws Exception {
        org.mockito.Mockito.doThrow(ConflictException.invalidState("این بازه دارای نوبت است"))
                .when(slotService).delete(USER_ID, 5L);

        mockMvc.perform(delete("/doctors/me/slots/5").with(as(RoleName.DOCTOR)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));
    }
}
