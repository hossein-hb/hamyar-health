package ir.ArkByte.hamyar.ticket.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketPriority;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.persistence.criteria.Predicate;

/**
 * Dynamic predicates of the caller's ticket list.
 *
 * <p>An optional filter is only added when it has a value, so PostgreSQL never has to infer the
 * type of a null parameter. Ownership is always part of the specification.</p>
 */
public final class TicketSpecifications {

    private TicketSpecifications() {
    }

    /** Tickets of {@code userId}, optionally narrowed by status and category. */
    public static Specification<Ticket> ownedBy(Long userId, TicketStatus status, TicketCategory category) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("id"), userId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * Administrator ticket search with optional filters. When {@code assignedToId} is non-null the
     * ticket must be assigned to that administrator; when {@code unassigned} is true the ticket
     * must have no assignee. The text query matches the subject or the numeric ticket id.
     */
    public static Specification<Ticket> adminSearch(Long assignedToId, boolean unassigned,
                                                    TicketStatus status, TicketCategory category,
                                                    TicketIssueType issueType, RoleName userRole,
                                                    TicketPriority priority, String q) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (issueType != null) {
                predicates.add(cb.equal(root.get("issueType"), issueType));
            }
            if (userRole != null) {
                predicates.add(cb.equal(root.get("user").get("role").get("name"), userRole));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (assignedToId != null) {
                predicates.add(cb.equal(root.get("assignedTo").get("id"), assignedToId));
            }
            if (unassigned) {
                predicates.add(cb.isNull(root.get("assignedTo")));
            }
            if (q != null && !q.isBlank()) {
                String term = q.trim().toLowerCase(Locale.ROOT);
                String escaped = term.replace("\\", "\\\\")
                        .replace("%", "\\%").replace("_", "\\_");
                Predicate subject = cb.like(cb.lower(root.get("subject")),
                        "%" + escaped + "%", '\\');
                Long id = parseId(term);
                if (id != null) {
                    predicates.add(cb.or(subject, cb.equal(root.get("id"), id)));
                } else {
                    predicates.add(subject);
                }
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Long parseId(String term) {
        try {
            return Long.valueOf(term);
        } catch (NumberFormatException notAnId) {
            return null;
        }
    }
}
