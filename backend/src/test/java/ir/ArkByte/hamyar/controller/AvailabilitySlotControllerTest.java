package ir.ArkByte.hamyar.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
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

    private SlotResponse publicSlot() {
        return new SlotResponse(5L, Instant.parse("2026-11-12T09:00:00Z"),
                Instant.parse("2026-11-12T09:30:00Z"), SlotSessionType.VIRTUAL, null, true,
                SlotStatus.AVAILABLE);
    }

    @Test
    @DisplayName("3.4.4 the public slot list needs no token")
    void publicSlotsAreOpen() throws Exception {
        when(slotService.listPublicSlots(eq(12L), any(SlotQueryParams.class), eq(false),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(publicSlot()), 0, 20, 1, 1));

        mockMvc.perform(get("/doctors/12/slots"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(5))
                .andExpect(jsonPath("$.content[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.content[0].isBookable").value(true))
                .andExpect(jsonPath("$.content[0].meetingUrl").doesNotExist());
    }

    @Test
    @DisplayName("3.4.4 includeUnavailable asks for the non-bookable windows too")
    void publicSlotsCanIncludeUnavailableWindows() throws Exception {
        SlotResponse booked = new SlotResponse(6L, Instant.parse("2026-11-12T10:00:00Z"),
                Instant.parse("2026-11-12T10:30:00Z"), SlotSessionType.VIRTUAL, null, false,
                SlotStatus.BOOKED);
        when(slotService.listPublicSlots(eq(12L), any(SlotQueryParams.class), eq(true),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(booked), 0, 20, 1, 1));

        mockMvc.perform(get("/doctors/12/slots").param("includeUnavailable", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("BOOKED"))
                .andExpect(jsonPath("$.content[0].isBookable").value(false));
    }

    @Test
    @DisplayName("3.4.4 the public slot list forwards the default pageable and filters")
    void publicSlotsForwardDefaultPageableAndFilters() throws Exception {
        when(slotService.listPublicSlots(eq(12L), any(SlotQueryParams.class), eq(false),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(publicSlot()), 0, 20, 1, 1));

        mockMvc.perform(get("/doctors/12/slots")
                        .param("from", "2026-11-09")
                        .param("to", "2026-11-23")
                        .param("sessionType", "VIRTUAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<SlotQueryParams> params = ArgumentCaptor.forClass(SlotQueryParams.class);
        verify(slotService).listPublicSlots(eq(12L), params.capture(), eq(false),
                pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(20, pageable.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Order.asc("startAt")), pageable.getValue().getSort());
        assertEquals(LocalDate.parse("2026-11-09"), params.getValue().from());
        assertEquals(LocalDate.parse("2026-11-23"), params.getValue().to());
        assertEquals(ConsultationType.VIRTUAL, params.getValue().sessionType());
    }

    @Test
    @DisplayName("3.4.4 the public slot list forwards explicit page and size")
    void publicSlotsForwardExplicitPageAndSize() throws Exception {
        when(slotService.listPublicSlots(eq(12L), any(SlotQueryParams.class), eq(false),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(publicSlot()), 1, 5, 7, 2));

        mockMvc.perform(get("/doctors/12/slots")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(2));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(slotService).listPublicSlots(eq(12L), any(SlotQueryParams.class), eq(false),
                pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(5, pageable.getValue().getPageSize());
    }

    @Test
    @DisplayName("3.4.11 the onlyOpen flag is accepted as a separate parameter")
    void ownSlotsAcceptOnlyOpen() throws Exception {
        when(slotService.listOwnSlots(eq(USER_ID), any(SlotQueryParams.class), eq(true),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(slot()), 0, 20, 1, 1));

        mockMvc.perform(get("/doctors/me/slots").with(as(RoleName.DOCTOR)).param("onlyOpen", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].isOpen").value(true));
    }

    @Test
    @DisplayName("3.4.11 the own slot list forwards the default pageable")
    void ownSlotsForwardDefaultPageable() throws Exception {
        when(slotService.listOwnSlots(eq(USER_ID), any(SlotQueryParams.class), eq(false),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(slot()), 0, 20, 1, 1));

        mockMvc.perform(get("/doctors/me/slots").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(slotService).listOwnSlots(eq(USER_ID), any(SlotQueryParams.class), eq(false),
                pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(20, pageable.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Order.asc("startAt")), pageable.getValue().getSort());
    }

    @Test
    @DisplayName("3.4.11 the own slot list forwards explicit page and size")
    void ownSlotsForwardExplicitPageAndSize() throws Exception {
        when(slotService.listOwnSlots(eq(USER_ID), any(SlotQueryParams.class), eq(true),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(slot()), 1, 5, 7, 2));

        mockMvc.perform(get("/doctors/me/slots").with(as(RoleName.DOCTOR))
                        .param("onlyOpen", "true")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(2));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(slotService).listOwnSlots(eq(USER_ID), any(SlotQueryParams.class), eq(true),
                pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(5, pageable.getValue().getPageSize());
    }

    @Test
    @DisplayName("3.4.9 POST with addressId returns 201 and locationAddress filled from the address text")
    void createSlotWithAddressIdReturnsSnapshot() throws Exception {
        DoctorSlotResponse response = new DoctorSlotResponse(5L, start(), start().plusSeconds(1800),
                SlotSessionType.IN_PERSON, "ونک, خیابان ولیعصر", true, null, true, null);
        when(slotService.create(eq(USER_ID), any())).thenReturn(response);

        mockMvc.perform(post("/doctors/me/slots").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startAt\":\"" + start() + "\",\"endAt\":\""
                                + start().plusSeconds(1800) + "\",\"sessionType\":\"IN_PERSON\","
                                + "\"addressId\":77}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.locationAddress").value("ونک, خیابان ولیعصر"));

        ArgumentCaptor<ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest> request =
                ArgumentCaptor.forClass(ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest.class);
        verify(slotService).create(eq(USER_ID), request.capture());
        assertEquals(77L, request.getValue().addressId());
    }

    @Test
    @DisplayName("3.4.9 POST with another doctor's addressId returns 404 RES-001")
    void createSlotWithForeignAddressIdIsNotFound() throws Exception {
        when(slotService.create(eq(USER_ID), any()))
                .thenThrow(new ResourceNotFoundException("نشانی یافت نشد"));

        mockMvc.perform(post("/doctors/me/slots").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startAt\":\"" + start() + "\",\"endAt\":\""
                                + start().plusSeconds(1800) + "\",\"sessionType\":\"IN_PERSON\","
                                + "\"addressId\":88}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("3.4.12 PUT with addressId updates the slot and returns its snapshot")
    void updateSlotWithAddressIdReturnsSnapshot() throws Exception {
        DoctorSlotResponse response = new DoctorSlotResponse(5L, start(), start().plusSeconds(1800),
                SlotSessionType.IN_PERSON, "ونک, خیابان ولیعصر", true, null, true, null);
        when(slotService.update(eq(USER_ID), eq(5L), any())).thenReturn(response);

        mockMvc.perform(put("/doctors/me/slots/5").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":77}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationAddress").value("ونک, خیابان ولیعصر"));

        ArgumentCaptor<ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest> request =
                ArgumentCaptor.forClass(ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest.class);
        verify(slotService).update(eq(USER_ID), eq(5L), request.capture());
        assertEquals(77L, request.getValue().addressId());
    }

    @Test
    @DisplayName("3.4.12 VIRTUAL together with addressId is 422 VAL-010")
    void virtualSlotWithAddressIdIsRejected() throws Exception {
        mockMvc.perform(put("/doctors/me/slots/5").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionType\":\"VIRTUAL\",\"addressId\":77}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));

        verify(slotService, never()).update(eq(USER_ID), eq(5L), any());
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
