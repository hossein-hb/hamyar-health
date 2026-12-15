package ir.ArkByte.hamyar.ticket.domain;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * Matrix of allowed issue types per caller role and ticket category.
 *
 * <p>The database check constraint accepts the union of both roles; the role-specific rule lives
 * here and is enforced by the ticket service. {@code ADMIN} (or any other role) may not open a
 * ticket and gets an empty list.</p>
 */
public final class TicketIssuePolicy {

    private static final Map<TicketCategory, List<TicketIssueType>> PATIENT_ISSUES =
            new EnumMap<>(Map.of(
                    TicketCategory.WALLET_TRANSACTION, List.of(
                            TicketIssueType.FAILED_WITHDRAWAL,
                            TicketIssueType.MONEY_DEDUCTED,
                            TicketIssueType.FAILED_DEPOSIT,
                            TicketIssueType.FAILED_REFUND),
                    TicketCategory.APPOINTMENT_SESSION, List.of(
                            TicketIssueType.DOCTOR_NO_SHOW,
                            TicketIssueType.POOR_INTERNET_QUALITY,
                            TicketIssueType.REFUND_REQUEST,
                            TicketIssueType.SESSION_TECHNICAL_ISSUE,
                            TicketIssueType.OTHER),
                    TicketCategory.OTHER, List.of(TicketIssueType.OTHER)));

    private static final Map<TicketCategory, List<TicketIssueType>> DOCTOR_ISSUES =
            new EnumMap<>(Map.of(
                    TicketCategory.WALLET_TRANSACTION, List.of(
                            TicketIssueType.FAILED_WITHDRAWAL,
                            TicketIssueType.MONEY_DEDUCTED,
                            TicketIssueType.FAILED_DEPOSIT,
                            TicketIssueType.EARNINGS_NOT_CREDITED),
                    TicketCategory.APPOINTMENT_SESSION, List.of(
                            TicketIssueType.PATIENT_NO_SHOW,
                            TicketIssueType.PATIENT_POOR_INTERNET_QUALITY,
                            TicketIssueType.SESSION_TECHNICAL_ISSUE,
                            TicketIssueType.OTHER),
                    TicketCategory.OTHER, List.of(TicketIssueType.OTHER)));

    private TicketIssuePolicy() {
    }

    /** Issue types of {@code category} that a caller with {@code role} may pick, in display order. */
    public static List<TicketIssueType> allowedIssueTypes(RoleName role, TicketCategory category) {
        if (role == null || category == null) {
            return List.of();
        }
        Map<TicketCategory, List<TicketIssueType>> matrix = switch (role) {
            case PATIENT -> PATIENT_ISSUES;
            case DOCTOR -> DOCTOR_ISSUES;
            default -> null;
        };
        return matrix == null ? List.of() : matrix.getOrDefault(category, List.of());
    }

    /** Whether {@code issueType} is valid for {@code role} and {@code category}. */
    public static boolean isAllowed(RoleName role, TicketCategory category, TicketIssueType issueType) {
        return issueType != null && allowedIssueTypes(role, category).contains(issueType);
    }
}
