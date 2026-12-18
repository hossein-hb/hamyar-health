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

import ir.ArkByte.hamyar.appointment.api.MedicalDocumentController;
import ir.ArkByte.hamyar.appointment.api.dto.MedicalDocumentResponse;
import ir.ArkByte.hamyar.appointment.service.MedicalDocumentService;
import ir.ArkByte.hamyar.common.exception.PayloadTooLargeException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.exception.UnsupportedMediaTypeException;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP role contract and safe response headers of the medical document endpoints. */
@WebMvcTest(MedicalDocumentController.class)
class MedicalDocumentControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MedicalDocumentService documentService;

    private MedicalDocumentResponse response() {
        return new MedicalDocumentResponse(77L, 501L, "test.pdf", "application/pdf",
                1024L, Instant.parse("2026-12-18T10:00:00Z"));
    }

    private MockMultipartFile pdf() {
        return new MockMultipartFile("file", "test.pdf", "application/pdf",
                "%PDF-1.4\nsynthetic".getBytes(StandardCharsets.US_ASCII));
    }

    @Test
    @DisplayName("patient upload returns 201 and no storage key or URL")
    void patientUploadsDocument() throws Exception {
        when(documentService.upload(eq(USER_ID), eq(501L), any())).thenReturn(response());

        mockMvc.perform(multipart("/appointments/501/documents").file(pdf())
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(77))
                .andExpect(jsonPath("$.appointmentId").value(501))
                .andExpect(jsonPath("$.fileName").value("test.pdf"))
                .andExpect(jsonPath("$.mimeType").value("application/pdf"))
                .andExpect(jsonPath("$.fileSize").value(1024))
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andExpect(jsonPath("$.downloadUrl").doesNotExist())
                .andExpect(jsonPath("$.url").doesNotExist());

        verify(documentService).upload(eq(USER_ID), eq(501L), any());
    }

    @Test
    @DisplayName("doctors and admins cannot use the patient upload endpoint")
    void uploadIsPatientOnly() throws Exception {
        mockMvc.perform(multipart("/appointments/501/documents").file(pdf())
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(multipart("/appointments/501/documents").file(pdf())
                        .with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("anonymous upload is 401")
    void anonymousUploadIsUnauthorized() throws Exception {
        mockMvc.perform(multipart("/appointments/501/documents").file(pdf()).with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("missing file part is 400 VAL-001 and never reaches storage or access logging")
    void missingFilePartIsBadRequestAndCreatesNothing() throws Exception {
        MockMultipartFile other = new MockMultipartFile("other", "notes.txt", "text/plain",
                "not a document".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/appointments/501/documents").file(other)
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"))
                .andExpect(jsonPath("$.message").value("بخش «file» لازم است"));

        verifyNoInteractions(documentService);
    }

    @Test
    @DisplayName("patient and assigned doctor list metadata")
    void partiesListDocuments() throws Exception {
        when(documentService.listForAppointment(eq(USER_ID), eq(501L)))
                .thenReturn(List.of(response()));

        mockMvc.perform(get("/appointments/501/documents").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(77))
                .andExpect(jsonPath("$[0].fileName").value("test.pdf"))
                .andExpect(jsonPath("$[0].storageKey").doesNotExist());

        mockMvc.perform(get("/appointments/501/documents").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("admin cannot list, view or download appointment documents")
    void adminIsForbidden() throws Exception {
        mockMvc.perform(get("/appointments/501/documents").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(get("/documents/77").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(get("/documents/77/download").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("anonymous list, metadata and download are 401")
    void anonymousReadsAreUnauthorized() throws Exception {
        mockMvc.perform(get("/appointments/501/documents"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
        mockMvc.perform(get("/documents/77"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
        mockMvc.perform(get("/documents/77/download"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("metadata view returns only safe fields")
    void metadataViewReturnsSafeFields() throws Exception {
        when(documentService.view(eq(USER_ID), eq(77L))).thenReturn(response());

        mockMvc.perform(get("/documents/77").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(77))
                .andExpect(jsonPath("$.fileName").value("test.pdf"))
                .andExpect(jsonPath("$.storageKey").doesNotExist());
    }

    @Test
    @DisplayName("non-party receives 404 for list, view and download")
    void nonPartyGetsNotFound() throws Exception {
        when(documentService.listForAppointment(eq(USER_ID), eq(501L)))
                .thenThrow(new ResourceNotFoundException("نوبت یافت نشد"));
        when(documentService.view(eq(USER_ID), eq(77L)))
                .thenThrow(new ResourceNotFoundException("مدرک پزشکی یافت نشد"));
        when(documentService.download(eq(USER_ID), eq(77L)))
                .thenThrow(new ResourceNotFoundException("مدرک پزشکی یافت نشد"));

        mockMvc.perform(get("/appointments/501/documents").with(as(RoleName.PATIENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
        mockMvc.perform(get("/documents/77").with(as(RoleName.PATIENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
        mockMvc.perform(get("/documents/77/download").with(as(RoleName.DOCTOR)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("download returns attachment bytes with safe headers")
    void downloadReturnsAttachment() throws Exception {
        byte[] bytes = "%PDF-1.4\nsynthetic".getBytes(StandardCharsets.US_ASCII);
        when(documentService.download(eq(USER_ID), eq(77L))).thenReturn(
                new MedicalDocumentService.DownloadedFile("test.pdf", "application/pdf", bytes));

        mockMvc.perform(get("/documents/77/download").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("test.pdf")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().bytes(bytes));
    }

    @Test
    @DisplayName("oversize and unsupported uploads map to 413 and 415")
    void uploadErrorsMapToApiCodes() throws Exception {
        when(documentService.upload(eq(USER_ID), eq(501L), any()))
                .thenThrow(new PayloadTooLargeException("حجم فایل مدرک بیش از ۱۰ مگابایت است"));
        mockMvc.perform(multipart("/appointments/501/documents").file(pdf())
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("VAL-003"));

        when(documentService.upload(eq(USER_ID), eq(501L), any()))
                .thenThrow(new UnsupportedMediaTypeException("نوع فایل پشتیبانی نمی‌شود"));
        mockMvc.perform(multipart("/appointments/501/documents").file(pdf())
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("VAL-002"));
    }

    @Test
    @DisplayName("custom media types are not accepted for the multipart upload")
    void uploadRequiresMultipart() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/appointments/501/documents")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
