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
            "virtual_sessions",
            "audit_logs",
            "provinces",
            "cities",
            "addresses",
            "wallets",
            "wallet_transactions",
            "payments",
            "payment_logs",
            "jaas_webhook_events",
            "jaas_participant_connections");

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

        // 20 ERD-v3 tables (family contacts and reminder actions removed) + the three geography
        // tables + the four wallet/payment tables + the JaaS webhook inbox (V19) + the JaaS
        // participant connections (V22).
        assertEquals(29, entityClasses.size(), "expected exactly 29 @Entity classes, found: " + entityClasses);
        assertEquals(new TreeSet<>(EXPECTED_TABLES), tables);
        assertEquals(29, new HashSet<>(tables).size(), "duplicate @Table names found");
    }
}
