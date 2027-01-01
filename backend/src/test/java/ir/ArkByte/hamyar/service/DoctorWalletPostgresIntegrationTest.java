package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.support.AbstractPostgresIntegrationTest;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.mapper.DoctorWalletMapper;
import ir.ArkByte.hamyar.wallet.service.DoctorWalletService;
import jakarta.persistence.EntityManager;

/**
 * Verifies the dedicated doctor wallet against the real PostgreSQL schema: provisioning one
 * wallet per doctor, preserving its stored balance, and returning only the owner's ledger entries.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DoctorWalletService.class, DoctorWalletMapper.class})
class DoctorWalletPostgresIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    @Autowired private EntityManager entityManager;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private DoctorRepository doctors;
    @Autowired private SpecialtyRepository specialties;
    @Autowired private DoctorFinancialAccountRepository accounts;
    @Autowired private DoctorFinancialTransactionRepository transactions;
    @Autowired private DoctorWalletService walletService;

    private Role doctorRole;
    private Specialty specialty;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registerPostgresProperties(registry);
    }

    @BeforeEach
    void setUp() {
        doctorRole = roles.findByName(RoleName.DOCTOR).orElseThrow();
        specialty = specialties.save(new Specialty("Doctor wallet integration " + UUID.randomUUID()));
    }

    @Test
    @DisplayName("first access provisions one zero-balance wallet and repeated access reuses it")
    void provisioningIsIdempotent() {
        Doctor doctor = seedDoctor();

        var first = walletService.getWallet(doctor.getUser().getId());
        var second = walletService.getWallet(doctor.getUser().getId());

        assertEquals(first.id(), second.id());
        assertEquals(0, first.balance().compareTo(new BigDecimal("0.00")));
        assertEquals(0, second.balance().compareTo(new BigDecimal("0.00")));
        assertEquals(1L, accounts.countByDoctorId(doctor.getId()));
    }

    @Test
    @DisplayName("wallet balance and history stay consistent with the existing immutable ledger")
    void balanceAndHistoryComeFromExistingLedger() {
        Doctor doctor = seedDoctor();
        walletService.getWallet(doctor.getUser().getId());
        DoctorFinancialAccount account = accounts.findByDoctorId(doctor.getId()).orElseThrow();
        account.applyBalances(new BigDecimal("120.00"), new BigDecimal("30.00"));
        accounts.saveAndFlush(account);
        transactions.saveAndFlush(new DoctorFinancialTransaction(account, null, null,
                DoctorFinancialTransaction.Type.APPOINTMENT_EARNING, new BigDecimal("120.00"),
                new BigDecimal("120.00"), new BigDecimal("30.00"), "PAYMENT", 77L));
        entityManager.clear();

        var wallet = walletService.getWallet(doctor.getUser().getId());
        var history = walletService.getTransactions(doctor.getUser().getId(),
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt", "id")));

        assertEquals(0, wallet.balance().compareTo(new BigDecimal("120.00")));
        assertEquals(0, wallet.outstandingDebt().compareTo(new BigDecimal("30.00")));
        assertEquals(1, history.content().size());
        var entry = history.content().get(0);
        assertEquals("APPOINTMENT_EARNING", entry.transactionType());
        assertEquals("COMPLETED", entry.status());
        assertEquals(0, entry.amount().compareTo(new BigDecimal("120.00")));
        assertEquals(0, entry.balanceAfter().compareTo(new BigDecimal("120.00")));
        assertEquals(0, entry.outstandingDebtAfter().compareTo(new BigDecimal("30.00")));
    }

    @Test
    @DisplayName("another doctor cannot see this doctor's wallet transactions")
    void historyIsScopedToOwningDoctor() {
        Doctor first = seedDoctor();
        walletService.getWallet(first.getUser().getId());
        DoctorFinancialAccount account = accounts.findByDoctorId(first.getId()).orElseThrow();
        account.applyBalances(new BigDecimal("80.00"), BigDecimal.ZERO);
        accounts.saveAndFlush(account);
        transactions.saveAndFlush(new DoctorFinancialTransaction(account, null, null,
                DoctorFinancialTransaction.Type.APPOINTMENT_EARNING, new BigDecimal("80.00"),
                new BigDecimal("80.00"), BigDecimal.ZERO, "PAYMENT", 78L));
        Doctor second = seedDoctor();
        entityManager.clear();

        var secondWallet = walletService.getWallet(second.getUser().getId());
        var secondHistory = walletService.getTransactions(second.getUser().getId(),
                PageRequest.of(0, 20));

        assertEquals(0, secondWallet.balance().compareTo(new BigDecimal("0.00")));
        assertTrue(secondHistory.content().isEmpty());
        assertEquals(1L, accounts.countByDoctorId(second.getId()));
    }

    private Doctor seedDoctor() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        User user = new User("doctor-wallet-" + suffix + "@example.test",
                "$2a$10$doctor.wallet.integration.test.hash", "Doctor Wallet",
                nationalId(suffix), doctorRole);
        user.setPasswordChangedAt(NOW);
        user = users.saveAndFlush(user);
        return doctors.saveAndFlush(new Doctor(user, specialty, "DW-" + suffix.substring(0, 20)));
    }

    private static String nationalId(String suffix) {
        long value = Math.floorMod(
                Long.parseUnsignedLong(suffix.substring(0, 15), 16), 9_000_000_000L)
                + 1_000_000_000L;
        return String.format("%010d", value);
    }
}
