package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.support.AbstractPostgresIntegrationTest;

/**
 * Verifies the V49 list-sort indexes against a real PostgreSQL database.
 * Runs via Testcontainers through {@link AbstractPostgresIntegrationTest} and skips when Docker
 * is unavailable. {@code HAMYAR_PG_TEST_URL} is only an optional connection override.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BackendListSortIndexesPostgresIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private Flyway flyway;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registerPostgresProperties(registry);
    }

    @Test
    @DisplayName("V49 adds the appointments and ticket createdAt DESC, id DESC indexes")
    void createdAtIdDescIndexesExist() {
        assertEquals(0, flyway.info().pending().length,
                "all PostgreSQL migrations must be applied before checking the V49 indexes");
        assertNotNull(flyway.info().current(), "Flyway must report an applied schema version");
        flyway.validate();

        String appointmentsIndex = indexDef("ix_appointments_created_id");
        assertTrue(appointmentsIndex.contains("USING btree (created_at DESC, id DESC)"),
                appointmentsIndex);

        String ticketIndex = indexDef("ix_ticket_created_id");
        assertTrue(ticketIndex.contains("USING btree (created_at DESC, id DESC)"), ticketIndex);

        String existingTicketUserIndex = indexDef("ix_ticket_user_id");
        assertTrue(existingTicketUserIndex.contains("USING btree (user_id, created_at DESC)"),
                existingTicketUserIndex);
    }

    private String indexDef(String name) {
        return jdbc.queryForObject(
                "select indexdef from pg_indexes where schemaname = current_schema() "
                        + "and indexname = ?",
                String.class, name);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
