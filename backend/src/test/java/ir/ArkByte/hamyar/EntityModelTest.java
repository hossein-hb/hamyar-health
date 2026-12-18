package ir.ArkByte.hamyar;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

/**
 * Verifies that the JPA entity layer matches the schema tables, without a database.
 */
class EntityModelTest {

    private static final String BASE_PACKAGE = "ir.ArkByte.hamyar";

    private static final Set<String> EXPECTED_TABLES = Set.of(
            "roles",
            "users",
            "refresh_tokens",
            "user_preferences",
            "specialties",
            "doctors",
            "session_types",
            "availability_slots",
            "appointments",
            "booking_proposals",
            "reminders",
            "notifications",
            "ai_assessments",
            "doctor_reviews",
            "medical_documents",
            "document_access_logs",
            "prescriptions",
            "prescription_items",
            "prescription_documents",
            "prescription_document_access_logs",
            "virtual_sessions",
            "audit_logs",
            "provinces",
            "cities",
            "addresses",
            "wallets",
            "wallet_transactions",
            "payments",
            "payment_logs",
            "commission_policies",
            "payment_allocations",
            "doctor_financial_accounts",
            "doctor_financial_transactions",
            "doctor_withdrawals",
            "platform_financial_accounts",
            "platform_financial_transactions",
            "cancellation_policies",
            "cancellation_policy_rules",
            "appointment_cancellations",
            "refund_transactions",
            "jaas_participant_connections",
            "jaas_webhook_events",
            "ticket",
            "ticket_message");

    @Test
    void entitiesMapExactlyTheExpectedTables() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));

        List<Class<?>> entityClasses = new ArrayList<>();
        for (var candidate : scanner.findCandidateComponents(BASE_PACKAGE)) {
            entityClasses.add(Class.forName(candidate.getBeanClassName()));
        }

        Set<String> tables = new TreeSet<>();
        for (Class<?> entityClass : entityClasses) {
            Table table = entityClass.getAnnotation(Table.class);
            tables.add(table.name());
        }

        // Existing entities plus appointment finance, doctor withdrawals, and JaaS persistence.
        assertEquals(44, entityClasses.size(), "expected exactly 44 @Entity classes, found: " + entityClasses);
        assertEquals(new TreeSet<>(EXPECTED_TABLES), tables);
        assertEquals(44, new HashSet<>(tables).size(), "duplicate @Table names found");
    }
}
