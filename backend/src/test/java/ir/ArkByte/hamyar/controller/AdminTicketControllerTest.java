package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.ticket.api.AdminTicketController;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketMessageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketStatsResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.ReplyTicketRequest;
import ir.ArkByte.hamyar.ticket.api.dto.TicketAssigneeSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketRequesterSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.UpdateTicketPriorityRequest;
import ir.ArkByte.hamyar.ticket.api.dto.UpdateTicketStatusRequest;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketPriority;
import ir.ArkByte.hamyar.ticket.domain.TicketSenderType;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.service.AdminTicketService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract and role rules of the administrator ticket endpoints. */
@WebMvcTest(AdminTicketController.class)
class AdminTicketControllerTest extends WebMvcTestSupport {

    private static final long ADMIN_ID = USER_ID;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminTicketService adminTicketService;

    private AdminTicketSummaryResponse summary() {
        return new AdminTicketSummaryResponse(71L, TicketCategory.WALLET_TRANSACTION,
                TicketIssueType.FAILED_WITHDRAWAL, "برداشت ناموفق", TicketStatus.OPEN, null,
                NOW, NOW, 1, new TicketRequesterSummaryResponse(1L, "سارا محمدی", RoleName.PATIENT),
                null);
    }

    private AdminTicketDetailResponse detail(TicketStatus status) {
        return new AdminTicketDetailResponse(71L, TicketCategory.WALLET_TRANSACTION,
                TicketIssueType.FAILED_WITHDRAWAL, "برداشت ناموفق",
                "مبلغ از حساب کم شد ولی برداشت انجام نشد.", status, TicketPriority.HIGH,
                NOW, NOW, 1, new TicketRequesterSummaryResponse(1L, "سارا محمدی", RoleName.PATIENT),
                "sara@example.com", "09121234567",
                new TicketAssigneeSummaryResponse(ADMIN_ID, "علی رضایی"),
                null, null, null, null, List.of(new AdminTicketMessageResponse(81L,
                        "پاسخ پشتیبان", NOW, TicketSenderType.SUPPORT, ADMIN_ID, "علی رضایی",
                        RoleName.ADMIN)));
    }

    @Test
    @DisplayName("ADMIN lists tickets with filters and gets 200")
    void adminListsTickets() throws Exception {
        when(adminTicketService.list(eq(ADMIN_ID), eq(TicketStatus.OPEN), eq(null), eq(null),
                eq(RoleName.PATIENT), eq(TicketPriority.HIGH), eq(true), eq(null), eq("برداشت"),
                eq("oldest"), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(List.of(summary()), 0, 20, 1, 1));

        mockMvc.perform(get("/admin/tickets")
                        .param("status", "OPEN")
                        .param("userRole", "PATIENT")
                        .param("priority", "HIGH")
                        .param("assignedToMe", "true")
                        .param("q", "برداشت")
                        .param("sort", "oldest")
                        .with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(71))
                .andExpect(jsonPath("$.content[0].requester.role").value("PATIENT"))
                .andExpect(jsonPath("$.content[0].messageCount").value(1));
    }

    @Test
    @DisplayName("ADMIN reads ticket stats and detail")
    void adminReadsStatsAndDetail() throws Exception {
        when(adminTicketService.stats())
                .thenReturn(new AdminTicketStatsResponse(10, 3, 2, 4, 1, 5));
        when(adminTicketService.detail(ADMIN_ID, 71L)).thenReturn(detail(TicketStatus.OPEN));

        mockMvc.perform(get("/admin/tickets/stats").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(10))
                .andExpect(jsonPath("$.inReview").value(2))
                .andExpect(jsonPath("$.unassigned").value(5));

        mockMvc.perform(get("/admin/tickets/71").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(71))
                .andExpect(jsonPath("$.requesterEmail").value("sara@example.com"))
                .andExpect(jsonPath("$.assignee").doesNotExist())
                .andExpect(jsonPath("$.assignedTo.id").value(ADMIN_ID))
                .andExpect(jsonPath("$.messages[0].senderName").value("علی رضایی"))
                .andExpect(jsonPath("$.messages[0].senderRole").value("ADMIN"));
    }

    @Test
    @DisplayName("a missing ticket gives 404 RES-001")
    void missingTicketIs404() throws Exception {
        when(adminTicketService.detail(ADMIN_ID, 999L))
                .thenThrow(new ResourceNotFoundException("تیکت یافت نشد"));

        mockMvc.perform(get("/admin/tickets/999").with(as(RoleName.ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("ADMIN changes status with 200 and validation errors give 422 VAL-010")
    void adminChangesStatus() throws Exception {
        when(adminTicketService.updateStatus(eq(ADMIN_ID), eq(71L), any(UpdateTicketStatusRequest.class)))
                .thenReturn(detail(TicketStatus.IN_REVIEW));

        mockMvc.perform(patch("/admin/tickets/71/status").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"IN_REVIEW","note":"در حال بررسی"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_REVIEW"))
                .andExpect(jsonPath("$.assignedTo.id").value(ADMIN_ID));

        mockMvc.perform(patch("/admin/tickets/71/status").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"note":"بدون وضعیت"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("status"));
    }

    @Test
    @DisplayName("a disallowed transition is 409 BIZ-004")
    void conflictIs409() throws Exception {
        when(adminTicketService.updateStatus(eq(ADMIN_ID), eq(71L), any(UpdateTicketStatusRequest.class)))
                .thenThrow(ConflictException.invalidState("تغییر وضعیت مجاز نیست"));

        mockMvc.perform(patch("/admin/tickets/71/status").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"RESOLVED","note":"حل شد"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));

        when(adminTicketService.updatePriority(eq(ADMIN_ID), eq(71L), any(UpdateTicketPriorityRequest.class)))
                .thenThrow(ConflictException.invalidState("تیکت بسته است"));
        mockMvc.perform(patch("/admin/tickets/71/priority").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"priority":"HIGH"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));

        when(adminTicketService.reply(eq(ADMIN_ID), eq(71L), any(ReplyTicketRequest.class)))
                .thenThrow(ConflictException.invalidState("تیکت بسته است"));
        mockMvc.perform(post("/admin/tickets/71/messages").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"پاسخ جدید"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));
    }

    @Test
    @DisplayName("ADMIN changes priority and replies; reply is 201")
    void adminPriorityAndReply() throws Exception {
        when(adminTicketService.updatePriority(eq(ADMIN_ID), eq(71L), any(UpdateTicketPriorityRequest.class)))
                .thenReturn(detail(TicketStatus.OPEN));
        when(adminTicketService.reply(eq(ADMIN_ID), eq(71L), any(ReplyTicketRequest.class)))
                .thenReturn(new AdminTicketMessageResponse(82L, "پاسخ جدید", NOW,
                        TicketSenderType.SUPPORT, ADMIN_ID, "علی رضایی", RoleName.ADMIN));

        mockMvc.perform(patch("/admin/tickets/71/priority").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"priority":"HIGH"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("HIGH"));

        mockMvc.perform(post("/admin/tickets/71/messages").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"  پاسخ جدید  "}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(82))
                .andExpect(jsonPath("$.senderName").value("علی رضایی"))
                .andExpect(jsonPath("$.senderType").value("SUPPORT"));
    }

    @Test
    @DisplayName("an empty reply message gives 422 VAL-010")
    void replyValidationIs422() throws Exception {
        mockMvc.perform(post("/admin/tickets/71/messages").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"   "}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));

        verify(adminTicketService, never()).reply(any(), any(), any());
    }

    @Test
    @DisplayName("service validation failure on status note is 422 VAL-010")
    void statusFieldValidationIs422() throws Exception {
        when(adminTicketService.updateStatus(eq(ADMIN_ID), eq(71L), any(UpdateTicketStatusRequest.class)))
                .thenThrow(new FieldValidationException("note", "ثبت توضیح الزامی است"));

        mockMvc.perform(patch("/admin/tickets/71/status").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"RESOLVED"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("note"));
    }

    @Test
    @DisplayName("anonymous is 401 and PATIENT/DOCTOR get 403 on admin tickets")
    void roleProtection() throws Exception {
        mockMvc.perform(get("/admin/tickets").with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));

        mockMvc.perform(get("/admin/tickets").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
        mockMvc.perform(get("/admin/tickets").with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
        mockMvc.perform(get("/admin/tickets/stats").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/tickets/71/messages").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"سلام"}
                                """))
                .andExpect(status().isForbidden());

        verify(adminTicketService, never()).list(                any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), anyInt(), anyInt());
        verify(adminTicketService, never()).stats();
        verify(adminTicketService, never()).reply(any(), any(), any());
    }

    @Test
    @DisplayName("ADMIN cannot access the user ticket endpoints")
    void adminCannotUseUserTickets() throws Exception {
        mockMvc.perform(get("/tickets").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
        mockMvc.perform(get("/tickets/meta").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden());
    }
}
