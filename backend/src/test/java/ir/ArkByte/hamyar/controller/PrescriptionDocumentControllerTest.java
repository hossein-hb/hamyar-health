package ir.ArkByte.hamyar.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.api.PrescriptionDocumentController;
import ir.ArkByte.hamyar.appointment.api.dto.PrescriptionDocumentResponse;
import ir.ArkByte.hamyar.appointment.service.PrescriptionDocumentService;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.PayloadTooLargeException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.exception.UnsupportedMediaTypeException;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP role contract and safe response headers of the prescription document endpoints. */
@WebMvcTest(PrescriptionDocumentController.class)
class PrescriptionDocumentControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PrescriptionDocumentService documentService;

    private PrescriptionDocumentResponse response() {
        return new PrescriptionDocumentResponse(87L, 501L, "prescription.pdf", "application/pdf",
                1024L, Instant.parse("2026-12-18T10:00:00Z"));
    }

    private MockMultipartFile pdf() {
        return new MockMultipartFile("file", "prescription.pdf", "application/pdf",
                "%PDF-1.4\nsynthetic".getBytes(StandardCharsets.US_ASCII));
    }

    @Test
    @DisplayName("assigned doctor upload returns 201 and no storage key or URL")
    void doctorUploadsPrescription() throws Exception {
        when(documentService.upload(eq(USER_ID), eq(501L), any())).thenReturn(response());

        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(pdf())
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(87))
                .andExpect(jsonPath("$.appointmentId").value(501))
                .andExpect(jsonPath("$.fileName").value("prescription.pdf"))
                .andExpect(jsonPath("$.mimeType").value("application/pdf"))
                .andExpect(jsonPath("$.fileSize").value(1024))
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andExpect(jsonPath("$.downloadUrl").doesNotExist())
                .andExpect(jsonPath("$.url").doesNotExist());

        verify(documentService).upload(eq(USER_ID), eq(501L), any());
    }

    @Test
    @DisplayName("patients and admins cannot use the doctor upload endpoint")
    void uploadIsDoctorOnly() throws Exception {
        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(pdf())
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(pdf())
                        .with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verifyNoInteractions(documentService);
    }

    @Test
    @DisplayName("anonymous upload is 401")
    void anonymousUploadIsUnauthorized() throws Exception {
        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(pdf())
                        .with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("missing file part is 400 VAL-001 and never reaches storage or access logging")
    void missingFilePartIsBadRequest() throws Exception {
        MockMultipartFile other = new MockMultipartFile("other", "notes.txt", "text/plain",
                "not a prescription".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(other)
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"))
                .andExpect(jsonPath("$.message").value("بخش «file» لازم است"));

        verifyNoInteractions(documentService);
    }

    @Test
    @DisplayName("another doctor receives 404 and a non-completed appointment receives 409")
    void uploadOwnershipAndStatusErrors() throws Exception {
        when(documentService.upload(eq(USER_ID), eq(501L), any()))
                .thenThrow(new ResourceNotFoundException("نوبت یافت نشد"));
        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(pdf())
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));

        when(documentService.upload(eq(USER_ID), eq(501L), any()))
                .thenThrow(ConflictException.invalidState("صدور نسخه فقط برای نوبت تکمیل‌شده مجاز است"));
        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(pdf())
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));
    }

    @Test
    @DisplayName("patient and assigned doctor list metadata")
    void partiesListPrescriptions() throws Exception {
        when(documentService.listForAppointment(eq(USER_ID), eq(501L)))
                .thenReturn(List.of(response()));

        mockMvc.perform(get("/appointments/501/prescription-documents").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(87))
                .andExpect(jsonPath("$[0].fileName").value("prescription.pdf"))
                .andExpect(jsonPath("$[0].storageKey").doesNotExist());

        mockMvc.perform(get("/appointments/501/prescription-documents").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("admin cannot list, view or download prescription documents")
    void adminIsForbidden() throws Exception {
        mockMvc.perform(get("/appointments/501/prescription-documents").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(get("/prescription-documents/87").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(get("/prescription-documents/87/download").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("anonymous list, metadata and download are 401")
    void anonymousReadsAreUnauthorized() throws Exception {
        mockMvc.perform(get("/appointments/501/prescription-documents"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
        mockMvc.perform(get("/prescription-documents/87"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
        mockMvc.perform(get("/prescription-documents/87/download"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("metadata view returns only safe fields")
    void metadataViewReturnsSafeFields() throws Exception {
        when(documentService.view(eq(USER_ID), eq(87L))).thenReturn(response());

        mockMvc.perform(get("/prescription-documents/87").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(87))
                .andExpect(jsonPath("$.fileName").value("prescription.pdf"))
                .andExpect(jsonPath("$.storageKey").doesNotExist());
    }

    @Test
    @DisplayName("unrelated parties receive 404 for list, view and download")
    void nonPartyGetsNotFound() throws Exception {
        when(documentService.listForAppointment(eq(USER_ID), eq(501L)))
                .thenThrow(new ResourceNotFoundException("نوبت یافت نشد"));
        when(documentService.view(eq(USER_ID), eq(87L)))
                .thenThrow(new ResourceNotFoundException("نسخه‌ای یافت نشد"));
        when(documentService.download(eq(USER_ID), eq(87L)))
                .thenThrow(new ResourceNotFoundException("نسخه‌ای یافت نشد"));

        mockMvc.perform(get("/appointments/501/prescription-documents").with(as(RoleName.PATIENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
        mockMvc.perform(get("/prescription-documents/87").with(as(RoleName.DOCTOR)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
        mockMvc.perform(get("/prescription-documents/87/download").with(as(RoleName.DOCTOR)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("download returns attachment bytes with safe headers")
    void downloadReturnsAttachment() throws Exception {
        byte[] bytes = "%PDF-1.4\nsynthetic".getBytes(StandardCharsets.US_ASCII);
        when(documentService.download(eq(USER_ID), eq(87L))).thenReturn(
                new PrescriptionDocumentService.DownloadedFile("prescription.pdf",
                        "application/pdf", bytes));

        mockMvc.perform(get("/prescription-documents/87/download").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("prescription.pdf")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().bytes(bytes));
    }

    @Test
    @DisplayName("oversize and unsupported uploads map to 413 and 415")
    void uploadErrorsMapToApiCodes() throws Exception {
        when(documentService.upload(eq(USER_ID), eq(501L), any()))
                .thenThrow(new PayloadTooLargeException("حجم فایل نسخه بیش از ۱۰ مگابایت است"));
        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(pdf())
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("VAL-003"));

        when(documentService.upload(eq(USER_ID), eq(501L), any()))
                .thenThrow(new UnsupportedMediaTypeException("نوع فایل پشتیبانی نمی‌شود"));
        mockMvc.perform(multipart("/appointments/501/prescription-documents").file(pdf())
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("VAL-002"));
    }

    @Test
    @DisplayName("non-multipart requests are not accepted for upload")
    void uploadRequiresMultipart() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/appointments/501/prescription-documents")
                        .with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
