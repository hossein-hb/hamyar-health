package ir.ArkByte.hamyar.ticket.repository;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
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
}
