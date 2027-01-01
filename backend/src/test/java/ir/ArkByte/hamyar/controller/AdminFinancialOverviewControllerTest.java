package ir.ArkByte.hamyar.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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

import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.FinancialController;
import ir.ArkByte.hamyar.payment.api.dto.FinancialLedgerEntryResponse;
import ir.ArkByte.hamyar.payment.api.dto.PlatformFinancialSummaryResponse;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.payment.service.FinancialQueryService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract and authorization of the admin platform financial overview. */
@WebMvcTest(FinancialController.class)
class AdminFinancialOverviewControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CommissionPolicyService commissionPolicyService;

    @MockitoBean
    private FinancialQueryService financialQueryService;

    private PlatformFinancialSummaryResponse summary() {
        return new PlatformFinancialSummaryResponse(new BigDecimal("123456.78"), "IRT", "SIMULATED",
                new BigDecimal("900000.00"), new BigDecimal("125000.00"),
                new BigDecimal("36000.00"));
    }

    @Test
    @DisplayName("ADMIN receives the platform overview and date range is forwarded")
    void adminGetsPlatformOverviewWithDateRange() throws Exception {
        Instant from = Instant.parse("2027-01-01T00:00:00Z");
        Instant to = Instant.parse("2027-02-01T00:00:00Z");
        when(financialQueryService.platformSummary(USER_ID, from, to)).thenReturn(summary());

        mockMvc.perform(get("/financial/admin/platform/summary").with(as(RoleName.ADMIN))
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(123456.78))
                .andExpect(jsonPath("$.successfulIncomingPayments").value(900000.00))
                .andExpect(jsonPath("$.totalRefunds").value(125000.00))
                .andExpect(jsonPath("$.netPlatformRevenue").value(36000.00))
                .andExpect(jsonPath("$.currency").value("IRT"));

        verify(financialQueryService).platformSummary(USER_ID, from, to);
    }

    @Test
    @DisplayName("ADMIN receives the platform ledger filtered by date range")
    void adminGetsPlatformLedgerWithDateRange() throws Exception {
        Instant from = Instant.parse("2027-01-01T00:00:00Z");
        Instant to = Instant.parse("2027-02-01T00:00:00Z");
        var entry = new FinancialLedgerEntryResponse(201L, "APPOINTMENT_COMMISSION",
                new BigDecimal("40000.00"), new BigDecimal("40000.00"), "PAYMENT", 51L,
                501L, 51L, Instant.parse("2027-01-10T10:00:00Z"), "SIMULATED");
        when(financialQueryService.platformLedger(eq(USER_ID), eq(from), eq(to),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(entry), 0, 20, 1, 1));

        mockMvc.perform(get("/financial/admin/platform/ledger").with(as(RoleName.ADMIN))
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].transactionType").value("APPOINTMENT_COMMISSION"))
                .andExpect(jsonPath("$.totalElements").value(1));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(financialQueryService).platformLedger(eq(USER_ID), eq(from), eq(to),
                captor.capture());
        assertEquals(Sort.by(Sort.Order.desc("createdAt")), captor.getValue().getSort());
    }

    @Test
    @DisplayName("patient and doctor cannot read platform summary or ledger")
    void nonAdminCannotReadPlatformFinancials() throws Exception {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            mockMvc.perform(get("/financial/admin/platform/summary").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
            mockMvc.perform(get("/financial/admin/platform/ledger").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
        }
        verifyNoInteractions(financialQueryService);
    }

    @Test
    @DisplayName("anonymous requests are 401 AUTH-002")
    void anonymousCannotReadPlatformFinancials() throws Exception {
        mockMvc.perform(get("/financial/admin/platform/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
        mockMvc.perform(get("/financial/admin/platform/ledger"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }
}
