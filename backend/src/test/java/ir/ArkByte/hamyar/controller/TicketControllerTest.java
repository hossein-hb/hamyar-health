package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.ticket.api.TicketController;
import ir.ArkByte.hamyar.ticket.api.dto.CreateTicketRequest;
import ir.ArkByte.hamyar.ticket.api.dto.TicketAppointmentSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketDoctorFinancialTransactionSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketMessageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketWalletTransactionSummaryResponse;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketSenderType;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.mapper.TicketMapper;
import ir.ArkByte.hamyar.ticket.service.TicketService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.wallet.domain.WalletTransactionType;

/** HTTP contract of the user-side ticket endpoints for patients and doctors. */
@WebMvcTest(TicketController.class)
class TicketControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketService ticketService;

    private TicketDetailResponse createdTicket() {
        return new TicketDetailResponse(900L, TicketCategory.WALLET_TRANSACTION,
                TicketIssueType.FAILED_WITHDRAWAL, "برداشت ناموفق",
                "مبلغ از حساب کم شد ولی برداشت انجام نشد.", TicketStatus.OPEN, NOW, NOW, 0,
                new TicketWalletTransactionSummaryResponse(41L, WalletTransactionType.DEBIT,
                        new BigDecimal("50000.00"), new BigDecimal("10000.00"),
                        "APPOINTMENT_PAYMENT", 501L, "پرداخت نوبت", NOW),
                null, null, null, List.of());
    }

    @Test
    @DisplayName("a patient creates a ticket and gets 201")
    void patientCreatesTicket() throws Exception {
        when(ticketService.create(eq(USER_ID), eq(RoleName.PATIENT), any(CreateTicketRequest.class)))
                .thenReturn(createdTicket());

        mockMvc.perform(post("/tickets").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"WALLET_TRANSACTION","issueType":"FAILED_WITHDRAWAL",
                                 "subject":"برداشت ناموفق",
                                 "description":"مبلغ از حساب کم شد ولی برداشت انجام نشد.",
                                 "walletTransactionId":41}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(900))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.walletTransaction.id").value(41))
                .andExpect(jsonPath("$.messages").isArray());

        verify(ticketService).create(eq(USER_ID), eq(RoleName.PATIENT), any(CreateTicketRequest.class));
    }

    @Test
    @DisplayName("a doctor creates an appointment ticket and gets 201")
    void doctorCreatesTicket() throws Exception {
        when(ticketService.create(eq(USER_ID), eq(RoleName.DOCTOR), any(CreateTicketRequest.class)))
                .thenReturn(new TicketDetailResponse(901L, TicketCategory.APPOINTMENT_SESSION,
                        TicketIssueType.PATIENT_NO_SHOW, "عدم حضور بیمار",
                        "بیمار در جلسه حضور پیدا نکرد.", TicketStatus.OPEN, NOW, NOW, 0, null, null,
                        new TicketAppointmentSummaryResponse(501L, NOW, NOW.plusSeconds(1800),
                                ConsultationType.VIRTUAL, AppointmentStatus.CONFIRMED,
                                "دکتر تست", "بیمار تست"),
                        null, List.of()));

        mockMvc.perform(post("/tickets").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"APPOINTMENT_SESSION","issueType":"PATIENT_NO_SHOW",
                                 "subject":"عدم حضور بیمار",
                                 "description":"بیمار در جلسه حضور پیدا نکرد.",
                                 "appointmentId":501}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(901))
                .andExpect(jsonPath("$.appointment.id").value(501))
                .andExpect(jsonPath("$.walletTransaction").doesNotExist());

        verify(ticketService).create(eq(USER_ID), eq(RoleName.DOCTOR), any(CreateTicketRequest.class));
    }

    @Test
    @DisplayName("a doctor creates a wallet ticket linked to a doctor financial transaction")
    void doctorCreatesDoctorFinancialTicket() throws Exception {
        when(ticketService.create(eq(USER_ID), eq(RoleName.DOCTOR), any(CreateTicketRequest.class)))
                .thenReturn(new TicketDetailResponse(902L, TicketCategory.WALLET_TRANSACTION,
                        TicketIssueType.EARNINGS_NOT_CREDITED, "درآمد جلسه",
                        "درآمد جلسه به کیف پول من واریز نشد.", TicketStatus.OPEN, NOW, NOW, 0,
                        null,
                        new TicketDoctorFinancialTransactionSummaryResponse(61L, "APPOINTMENT_EARNING",
                                new BigDecimal("100000.00"), new BigDecimal("100000.00"),
                                BigDecimal.ZERO, "IRT", "PAYMENT", 99L, 501L, 77L, NOW),
                        null, null, List.of()));

        mockMvc.perform(post("/tickets").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"WALLET_TRANSACTION","issueType":"EARNINGS_NOT_CREDITED",
                                 "subject":"درآمد جلسه",
                                 "description":"درآمد جلسه به کیف پول من واریز نشد.",
                                 "doctorFinancialTransactionId":61}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(902))
                .andExpect(jsonPath("$.doctorFinancialTransaction.id").value(61))
                .andExpect(jsonPath("$.doctorFinancialTransaction.transactionType")
                        .value("APPOINTMENT_EARNING"))
                .andExpect(jsonPath("$.walletTransaction").doesNotExist());

        verify(ticketService).create(eq(USER_ID), eq(RoleName.DOCTOR), any(CreateTicketRequest.class));
    }

    @Test
    @DisplayName("an invalid ticket input is 422 VAL-010")
    void invalidInputIsUnprocessable() throws Exception {
        when(ticketService.create(eq(USER_ID), eq(RoleName.PATIENT), any(CreateTicketRequest.class)))
                .thenThrow(new FieldValidationException("issueType",
                        "نوع مشکل با دسته و نقش کاربر سازگار نیست"));

        mockMvc.perform(post("/tickets").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"APPOINTMENT_SESSION","issueType":"PATIENT_NO_SHOW",
                                 "subject":"عنوان","description":"توضیح کامل مشکل","appointmentId":501}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("issueType"));
    }

    @Test
    @DisplayName("DTO bean validation rejects invalid fields with 422 VAL-010")
    void beanValidationRejectsInvalidFields() throws Exception {
        mockMvc.perform(post("/tickets").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"OTHER","issueType":"OTHER","subject":"   ",
                                 "description":"کوتاه"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors").isArray());
        verifyNoInteractions(ticketService);
    }

    @Test
    @DisplayName("an unknown enum value or malformed JSON is 400 VAL-001")
    void malformedBodyIsBadRequest() throws Exception {
        mockMvc.perform(post("/tickets").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"NOT_A_CATEGORY\",\"issueType\":\"OTHER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"));
        verifyNoInteractions(ticketService);
    }

    @Test
    @DisplayName("an anonymous ticket request is 401 AUTH-002")
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(get("/tickets").with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
        mockMvc.perform(post("/tickets").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(ticketService);
    }

    @Test
    @DisplayName("ADMIN cannot use the user ticket endpoints")
    void adminIsForbidden() throws Exception {
        mockMvc.perform(get("/tickets").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
        mockMvc.perform(get("/tickets/900").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/tickets/meta").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(ticketService);
    }

    @Test
    @DisplayName("the list forwards paging and filters and returns the page envelope")
    void listSupportsPagingAndFilters() throws Exception {
        when(ticketService.list(USER_ID, TicketStatus.OPEN, TicketCategory.WALLET_TRANSACTION, 1, 5))
                .thenReturn(new PageResponse<>(List.of(new TicketSummaryResponse(900L,
                        TicketCategory.WALLET_TRANSACTION, TicketIssueType.FAILED_WITHDRAWAL,
                        "برداشت ناموفق", TicketStatus.OPEN, NOW, NOW, 2)), 1, 5, 6, 2));

        mockMvc.perform(get("/tickets").with(as(RoleName.PATIENT))
                        .param("page", "1")
                        .param("size", "5")
                        .param("status", "OPEN")
                        .param("category", "WALLET_TRANSACTION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(900))
                .andExpect(jsonPath("$.content[0].messageCount").value(2))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));

        verify(ticketService).list(USER_ID, TicketStatus.OPEN, TicketCategory.WALLET_TRANSACTION, 1, 5);
    }

    @Test
    @DisplayName("a ticket of another user is 404 RES-001")
    void foreignTicketIsNotFound() throws Exception {
        when(ticketService.detail(USER_ID, 900L))
                .thenThrow(new ResourceNotFoundException("تیکت یافت نشد"));

        mockMvc.perform(get("/tickets/900").with(as(RoleName.PATIENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("ticket detail returns admin replies with the support label")
    void detailReturnsAdminMessages() throws Exception {
        TicketDetailResponse detail = new TicketDetailResponse(900L, TicketCategory.OTHER,
                TicketIssueType.OTHER, "مشکل دیگر", "توضیح کامل مشکل", TicketStatus.IN_REVIEW,
                NOW, NOW, 2, null, null, null, null,
                List.of(new TicketMessageResponse(81L, "پیام کاربر", Instant.parse("2026-11-11T09:01:00Z"),
                                TicketSenderType.USER, "کاربر"),
                        new TicketMessageResponse(82L, "پاسخ پشتیبان", Instant.parse("2026-11-11T09:02:00Z"),
                                TicketSenderType.SUPPORT, "پشتیبان همیار")));
        when(ticketService.detail(USER_ID, 900L)).thenReturn(detail);

        mockMvc.perform(get("/tickets/900").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_REVIEW"))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[1].senderType").value("SUPPORT"))
                .andExpect(jsonPath("$.messages[1].senderLabel").value("پشتیبان همیار"));
    }

    @Test
    @DisplayName("ticket meta is different for a patient and a doctor")
    void metaDiffersByRole() throws Exception {
        TicketMapper mapper = new TicketMapper();
        when(ticketService.meta(RoleName.PATIENT)).thenReturn(mapper.toMeta(RoleName.PATIENT));
        when(ticketService.meta(RoleName.DOCTOR)).thenReturn(mapper.toMeta(RoleName.DOCTOR));

        mockMvc.perform(get("/tickets/meta").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[?(@.category=='APPOINTMENT_SESSION')].issueTypes[*].issueType",
                        org.hamcrest.Matchers.hasItem("DOCTOR_NO_SHOW")))
                .andExpect(jsonPath("$.categories[?(@.category=='APPOINTMENT_SESSION')].issueTypes[*].issueType",
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("PATIENT_NO_SHOW"))));

        mockMvc.perform(get("/tickets/meta").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[?(@.category=='APPOINTMENT_SESSION')].issueTypes[*].issueType",
                        org.hamcrest.Matchers.hasItem("PATIENT_NO_SHOW")))
                .andExpect(jsonPath("$.categories[?(@.category=='WALLET_TRANSACTION')].issueTypes[*].issueType",
                        org.hamcrest.Matchers.hasItem("EARNINGS_NOT_CREDITED")));

        verify(ticketService).meta(RoleName.PATIENT);
        verify(ticketService).meta(RoleName.DOCTOR);
    }
}
