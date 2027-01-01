package ir.ArkByte.hamyar.payment.service;

import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.RefundRequest;
import ir.ArkByte.hamyar.payment.domain.RefundRequestEvent;
import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
import ir.ArkByte.hamyar.payment.repository.RefundRequestEventRepository;
import ir.ArkByte.hamyar.user.domain.User;
import org.springframework.stereotype.Service;

/** Appends one immutable audit row for every refund-request state transition. */
@Service
public class RefundRequestStateService {

    private final RefundRequestEventRepository events;

    public RefundRequestStateService(RefundRequestEventRepository events) {
        this.events = events;
    }

    public void recordEvent(RefundRequest request, RefundRequestStatus fromStatus,
                            RefundRequestStatus toStatus, User actorUser, String actorLabel,
                            String reason, String metadata, Instant now) {
        events.save(new RefundRequestEvent(request, fromStatus, toStatus, actorUser,
                actorLabel, reason, metadata, now));
    }

    public static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder escaped = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (c < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) c));
                    } else {
                        escaped.append(c);
                    }
                }
            }
        }
        return escaped.toString();
    }
}
