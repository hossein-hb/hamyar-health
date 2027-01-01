package ir.ArkByte.hamyar.payment.api.dto;

import java.util.List;

/** Admin refund request detail with its append-only transition history. */
public record AdminRefundRequestDetailResponse(
        AdminRefundRequestResponse request,
        List<RefundRequestEventResponse> events) {
}
