package ir.ArkByte.hamyar.common.web;

import java.util.List;

/** Page envelope shared by every list endpoint of API v2 (Appendix C). */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
