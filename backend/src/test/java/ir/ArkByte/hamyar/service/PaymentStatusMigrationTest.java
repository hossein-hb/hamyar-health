package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import org.junit.jupiter.api.Test;

class PaymentStatusMigrationTest {

    @Test
    void forwardMigrationAllowsEveryApplicationStatusAndPreservesPaidTimestampInvariant() throws IOException {
        String migration;
        try (InputStream resource = getClass().getClassLoader().getResourceAsStream(
                "db/migration/V27__align_payment_status_constraints.sql")) {
            assertTrue(resource != null, "V27 migration must be available on the test classpath");
            migration = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(migration.contains("DROP CONSTRAINT ck_payments_status"));
        assertTrue(migration.contains("ADD CONSTRAINT ck_payments_status"));
        assertTrue(migration.contains("DROP CONSTRAINT ck_payments_approved_paid_at"));
        assertTrue(migration.contains("ADD CONSTRAINT ck_payments_approved_paid_at"));
        for (PaymentStatus status : PaymentStatus.values()) {
            assertTrue(migration.contains("'" + status.name() + "'"),
                    () -> "V27 must permit PaymentStatus." + status.name());
        }
        assertTrue(migration.contains("paid_at IS NOT NULL"));
        assertTrue(migration.contains("paid_at IS NULL"));
    }

    @Test
    void refundCapacityAndClaimOwnershipMigrationsMatchTheJavaModel() throws IOException {
        String refundMigration = resource("db/migration/V29__captured_amount_and_allocation_debt_link.sql");
        assertTrue(refundMigration.contains("captured_amount NUMERIC(19,2)"));
        assertTrue(refundMigration.contains("amount_refunded + refund_reserved_amount <= captured_amount"));
        assertTrue(refundMigration.contains("source_allocation_id BIGINT"));
        assertTrue(refundMigration.contains("REFERENCES payment_allocations (id)"));

        String claimMigration = resource(
                "db/migration/V28__refund_claim_ownership_and_cancellation_policy_immutability.sql");
        assertTrue(claimMigration.contains("ADD COLUMN claim_token UUID"));
        assertTrue(claimMigration.contains("CREATE TRIGGER trg_cancellation_policies_immutable_terms"));
        assertTrue(claimMigration.contains("OLD.active = FALSE AND NEW.active = TRUE"));
        String captureMigration = resource("db/migration/V30__enforce_captured_payment_state.sql");
        assertTrue(captureMigration.contains("ck_payments_capture_matches_status"));
        assertTrue(captureMigration.contains("trg_payments_captured_amount_immutable"));
    }

    private String resource(String name) throws IOException {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(name)) {
            assertTrue(input != null, () -> name + " must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
