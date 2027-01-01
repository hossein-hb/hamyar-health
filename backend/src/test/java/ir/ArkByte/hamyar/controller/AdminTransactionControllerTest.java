package ir.ArkByte.hamyar.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.AdminTransactionController;
import ir.ArkByte.hamyar.payment.api.dto.AdminTransactionResponse;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.service.AdminTransactionService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the administrator transaction list. */
@WebMvcTest(AdminTransactionController.class)
class AdminTransactionControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminTransactionService adminTransactionService;

    private AdminTransactionResponse transaction() {
        return new AdminTransactionResponse(701L, new BigDecimal("400000.00"), "IRT",
                PaymentStatus.APPROVED, PaymentPurpose.APPOINTMENT,
                PaymentFundingSource.GATEWAY, 41L, "سارا محمدی", 12L, "دکتر مریم احمدی",
                501L, AppointmentStatus.CONFIRMED, "MOCK", "REF-ALPHA-100",
                "پرداخت نوبت", Instant.parse("2026-12-17T09:00:00Z"),
                Instant.parse("2026-12-17T09:01:00Z"));
    }

    @Test
    @DisplayName("an admin receives one page of transactions with related user, doctor and appointment")
    void listIsServedToAdmin() throws Exception {
        when(adminTransactionService.list(isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(transaction()), 0, 20, 1, 1));

        mockMvc.perform(get("/admin/transactions").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(701))
                .andExpect(jsonPath("$.content[0].purpose").value("APPOINTMENT"))
                .andExpect(jsonPath("$.content[0].status").value("APPROVED"))
                .andExpect(jsonPath("$.content[0].amount").value(400000.00))
                .andExpect(jsonPath("$.content[0].userName").value("سارا محمدی"))
                .andExpect(jsonPath("$.content[0].doctorName").value("دکتر مریم احمدی"))
                .andExpect(jsonPath("$.content[0].appointmentId").value(501))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    @DisplayName("the default page is newest transaction first: createdAt DESC, id DESC")
    void listDefaultsToNewestFirst() throws Exception {
        when(adminTransactionService.list(isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/admin/transactions").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(adminTransactionService).list(isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), captor.capture());
        Pageable pageable = captor.getValue();
        assertEquals(0, pageable.getPageNumber());
        assertEquals(20, pageable.getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")),
                pageable.getSort());
    }

    @Test
    @DisplayName("the list forwards type, status, date window, ids, search and page")
    void listForwardsFiltersSearchAndPage() throws Exception {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2027-01-01T00:00:00Z");
        when(adminTransactionService.list(
                eq(PaymentPurpose.APPOINTMENT), eq(PaymentStatus.APPROVED), eq(from), eq(to),
                eq(41L), eq(12L), eq(501L), eq("REF-ALPHA"), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 2, 15, 0, 0));

        mockMvc.perform(get("/admin/transactions").with(as(RoleName.ADMIN))
                        .param("purpose", "APPOINTMENT")
                        .param("status", "APPROVED")
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("userId", "41")
                        .param("doctorId", "12")
                        .param("appointmentId", "501")
                        .param("q", "REF-ALPHA")
                        .param("page", "2")
                        .param("size", "15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(15));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(adminTransactionService).list(
                eq(PaymentPurpose.APPOINTMENT), eq(PaymentStatus.APPROVED), eq(from), eq(to),
                eq(41L), eq(12L), eq(501L), eq("REF-ALPHA"), captor.capture());
        assertEquals(2, captor.getValue().getPageNumber());
        assertEquals(15, captor.getValue().getPageSize());
    }

    @Test
    @DisplayName("a patient or a doctor gets 403 AUTH-011")
    void listRejectsNonAdmin() throws Exception {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            mockMvc.perform(get("/admin/transactions").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
        }
    }

    @Test
    @DisplayName("an anonymous request is 401 AUTH-002")
    void listRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/admin/transactions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("a sort field outside the whitelist is 400 VAL-001")
    void invalidSortFieldIsRejected() throws Exception {
        mockMvc.perform(get("/admin/transactions").with(as(RoleName.ADMIN))
                        .param("sort", "nonsense"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"));
    }
}
