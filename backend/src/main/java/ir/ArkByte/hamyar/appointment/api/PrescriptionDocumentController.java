package ir.ArkByte.hamyar.appointment.api;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.appointment.api.dto.PrescriptionDocumentResponse;
import ir.ArkByte.hamyar.appointment.service.PrescriptionDocumentService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Prescription documents uploaded by the assigned doctor of a completed appointment. Upload is
 * doctor-only for the doctor's own COMPLETED appointment; listing, metadata and download are
 * limited to its patient and assigned doctor. Edit, delete and cancel are intentionally absent.
 */
@Tag(name = "Prescription Documents", description = "Private prescription files uploaded by the "
        + "assigned doctor for a completed appointment. Metadata is visible only to the "
        + "appointment's patient and assigned doctor.")
@SecurityRequirements({
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "cookieAuth")
})
@RestController
public class PrescriptionDocumentController {

    private final PrescriptionDocumentService documentService;

    public PrescriptionDocumentController(PrescriptionDocumentService documentService) {
        this.documentService = documentService;
    }

    @Operation(operationId = "uploadPrescriptionDocument", summary = "Upload a prescription document",
            description = """
                    Uploads one `file` part to the caller's own `COMPLETED` appointment.
                    Allowed media types are `application/pdf`, `image/jpeg` and `image/png`, at
                    most 10 MiB; the file signature must match the declared type and the file name
                    must be safe. Storage uses an opaque server-generated key that is never returned.

                    Requires `ROLE_DOCTOR` and ownership of the appointment.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The stored prescription document metadata."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or does not belong to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the appointment is not "
                    + "`COMPLETED`."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the appointment quota is "
                    + "reached, or `VAL-010` the file name or content is invalid."),
            @ApiResponse(responseCode = "413", description = "`VAL-003` the file exceeds 10 MiB."),
            @ApiResponse(responseCode = "415", description = "`VAL-002` the media type or file "
                    + "signature is not supported.")
    })
    @PostMapping(path = "/appointments/{id}/prescription-documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public PrescriptionDocumentResponse upload(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Completed appointment id owned by the doctor.", example = "501")
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file) {
        return documentService.upload(principal.id(), id, file);
    }

    @Operation(operationId = "listPrescriptionDocuments",
            summary = "List appointment prescription documents",
            description = "Lists the metadata of prescription documents attached to an appointment. "
                    + "Only its patient or its assigned doctor may read the list.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The prescription document metadata list."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or the caller is not one of its parties.")
    })
    @GetMapping("/appointments/{id}/prescription-documents")
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR')")
    public List<PrescriptionDocumentResponse> list(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Appointment id.", example = "501")
            @PathVariable Long id) {
        return documentService.listForAppointment(principal.id(), id);
    }

    @Operation(operationId = "getPrescriptionDocument",
            summary = "Read one prescription document's metadata",
            description = "Returns metadata of a prescription document for the appointment's "
                    + "patient or assigned doctor and records a `VIEW` access log row.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The prescription document metadata."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the prescription document "
                    + "does not exist or the caller is not a party of its appointment.")
    })
    @GetMapping("/prescription-documents/{id}")
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR')")
    public PrescriptionDocumentResponse get(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Prescription document id.", example = "87")
            @PathVariable Long id) {
        return documentService.view(principal.id(), id);
    }

    @Operation(operationId = "downloadPrescriptionDocument",
            summary = "Download a prescription document",
            description = "Downloads the bytes of a prescription document for the appointment's "
                    + "patient or assigned doctor, records a `DOWNLOAD` access log row, and returns "
                    + "an attachment response with `Cache-Control: no-store`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The prescription document bytes as an attachment."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the prescription document "
                    + "does not exist or the caller is not a party of its appointment.")
    })
    @GetMapping("/prescription-documents/{id}/download")
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR')")
    public ResponseEntity<byte[]> download(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Prescription document id.", example = "87")
            @PathVariable Long id) {
        PrescriptionDocumentService.DownloadedFile file = documentService.download(principal.id(), id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mimeType()))
                .contentLength(file.content().length)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(file.content());
    }
}
