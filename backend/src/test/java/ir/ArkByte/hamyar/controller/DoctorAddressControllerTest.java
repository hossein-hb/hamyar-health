package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.api.DoctorAddressController;
import ir.ArkByte.hamyar.doctor.api.dto.AddressRequest;
import ir.ArkByte.hamyar.doctor.api.dto.AddressResponse;
import ir.ArkByte.hamyar.location.service.AddressService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the own-address endpoints (stage 1: Doctor 1-N Address). */
@WebMvcTest(DoctorAddressController.class)
class DoctorAddressControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AddressService addressService;

    private AddressResponse address() {
        return new AddressResponse(7L, "مطب اصلی", "02188888888", true, 280L,
                "تهران", "تهران", "ونک", "خیابان ولیعصر، پلاک ۱۰", "1234567890",
                new BigDecimal("35.7"), new BigDecimal("51.4"));
    }

    private static String body() {
        return "{\"label\":\"مطب اصلی\",\"phone\":\"02188888888\",\"cityId\":280,"
                + "\"district\":\"ونک\",\"addressLine\":\"خیابان ولیعصر، پلاک ۱۰\","
                + "\"postalCode\":\"1234567890\",\"lat\":35.7,\"lng\":51.4,\"isPrimary\":true}";
    }

    @Test
    @DisplayName("GET /doctors/me/addresses lists the own addresses for a doctor")
    void listReturnsOwnAddresses() throws Exception {
        when(addressService.list(USER_ID)).thenReturn(List.of(address()));

        mockMvc.perform(get("/doctors/me/addresses").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].label").value("مطب اصلی"))
                .andExpect(jsonPath("$[0].phone").value("02188888888"))
                .andExpect(jsonPath("$[0].isPrimary").value(true))
                .andExpect(jsonPath("$[0].cityId").value(280))
                .andExpect(jsonPath("$[0].province").value("تهران"))
                .andExpect(jsonPath("$[0].city").value("تهران"))
                .andExpect(jsonPath("$[0].addressLine").value("خیابان ولیعصر، پلاک ۱۰"))
                .andExpect(jsonPath("$[0].postalCode").value("1234567890"))
                .andExpect(jsonPath("$[0].lat").value(35.7))
                .andExpect(jsonPath("$[0].lng").value(51.4));
    }

    @Test
    @DisplayName("the address endpoints are DOCTOR-only: a patient gets 403 AUTH-011")
    void patientCannotUseAddressEndpoints() throws Exception {
        mockMvc.perform(get("/doctors/me/addresses").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(post("/doctors/me/addresses").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(put("/doctors/me/addresses/7").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(delete("/doctors/me/addresses/7").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("an anonymous address request is 401")
    void anonymousRequestIsRejected() throws Exception {
        mockMvc.perform(get("/doctors/me/addresses"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /doctors/me/addresses creates an address and returns 201")
    void createReturnsCreated() throws Exception {
        when(addressService.create(eq(USER_ID), any(AddressRequest.class))).thenReturn(address());

        mockMvc.perform(post("/doctors/me/addresses").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.isPrimary").value(true));

        ArgumentCaptor<AddressRequest> captor = ArgumentCaptor.forClass(AddressRequest.class);
        verify(addressService).create(eq(USER_ID), captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(280L, captor.getValue().cityId());
        org.junit.jupiter.api.Assertions.assertEquals("مطب اصلی", captor.getValue().label());
    }

    @Test
    @DisplayName("POST /doctors/me/addresses without cityId is 422 VAL-010")
    void createWithoutCityIdIsRejected() throws Exception {
        mockMvc.perform(post("/doctors/me/addresses").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"مطب\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));
    }

    @Test
    @DisplayName("PUT /doctors/me/addresses/{id} returns 404 RES-001 for another doctor's address")
    void updateAnotherDoctorsAddressIsNotFound() throws Exception {
        when(addressService.update(eq(USER_ID), eq(99L), any(AddressRequest.class)))
                .thenThrow(new ResourceNotFoundException("نشانی یافت نشد"));

        mockMvc.perform(put("/doctors/me/addresses/99").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("PUT /doctors/me/addresses/{id} updates an own address")
    void updateReturnsUpdatedAddress() throws Exception {
        when(addressService.update(eq(USER_ID), eq(7L), any(AddressRequest.class)))
                .thenReturn(address());

        mockMvc.perform(put("/doctors/me/addresses/7").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7));
    }

    @Test
    @DisplayName("DELETE /doctors/me/addresses/{id} returns 204")
    void deleteReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/doctors/me/addresses/7").with(as(RoleName.DOCTOR)))
                .andExpect(status().isNoContent());

        verify(addressService).delete(USER_ID, 7L);
    }

    @Test
    @DisplayName("DELETE /doctors/me/addresses/{id} is 409 BIZ-004 when a slot references it")
    void deleteReferencedAddressIsConflict() throws Exception {
        org.mockito.Mockito.doThrow(ConflictException.invalidState("referenced"))
                .when(addressService).delete(USER_ID, 7L);

        mockMvc.perform(delete("/doctors/me/addresses/7").with(as(RoleName.DOCTOR)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));
    }
}
