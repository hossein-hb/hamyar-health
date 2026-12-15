package ir.ArkByte.hamyar.common.web;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Page envelope shared by every list endpoint of API v2 (Appendix C). */
@Schema(description = "Page response. Requests use zero-based page indexes; sort uses field,direction.")
public record PageResponse<T>(
        @Schema(description = "Items for this page.") List<T> content,
        @Schema(description = "Zero-based current page index.", example = "0") int page,
        @Schema(description = "Requested page size.", example = "20") int size,
        @Schema(description = "Total matching item count.", example = "1") long totalElements,
        @Schema(description = "Total page count.", example = "1") int totalPages) {
}
