package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;

import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocation;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocationType;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentAllocationRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Posts an approved appointment payment into independent simulated ledgers atomically. */
@Service
public class AppointmentAllocationService {

    private static final short PLATFORM_ACCOUNT_ID = 1;
    /** Doctor earning allocation is 100% of the doctor NET fee; commission is added on top. */
    private static final BigDecimal DOCTOR_NET_SHARE_RATE = new BigDecimal("100.00");
    private final DoctorRepository doctors;
    private final UserRepository users;
    private final DoctorFinancialAccountRepository doctorAccounts;
    private final DoctorFinancialTransactionRepository doctorTransactions;
    private final PlatformFinancialAccountRepository platformAccounts;
    private final PlatformFinancialTransactionRepository platformTransactions;
    private final PaymentAllocationRepository allocations;

    public AppointmentAllocationService(DoctorRepository doctors, UserRepository users,
                                        DoctorFinancialAccountRepository doctorAccounts,
                                        DoctorFinancialTransactionRepository doctorTransactions,
                                        PlatformFinancialAccountRepository platformAccounts,
                                        PlatformFinancialTransactionRepository platformTransactions,
                                        PaymentAllocationRepository allocations) {
        this.doctors = doctors;
        this.users = users;
        this.doctorAccounts = doctorAccounts;
        this.doctorTransactions = doctorTransactions;
        this.platformAccounts = platformAccounts;
        this.platformTransactions = platformTransactions;
        this.allocations = allocations;
    }

    @Transactional
    public void allocate(Payment payment) {
        if (payment.getAppointment() == null || payment.getDoctor() == null
                || payment.getCommissionPolicy() == null) {
            throw new IllegalStateException("Appointment payment is missing its immutable allocation snapshot");
        }

        var doctor = doctors.findByIdForUpdate(payment.getDoctor().getId())
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
        boolean doctorUserActive = users.findActiveByIdForUpdate(doctor.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("کاربر پزشک یافت نشد"));
        if (doctor.getVerificationStatus() != DoctorVerificationStatus.VERIFIED || !doctorUserActive) {
            throw new ForbiddenOperationException("پزشک برای دریافت وجه این نوبت واجد شرایط نیست");
        }
        DoctorFinancialAccount doctorAccount = doctorAccounts.findByDoctorIdForUpdate(doctor.getId())
                .orElseGet(() -> doctorAccounts.saveAndFlush(new DoctorFinancialAccount(doctor)));

        BigDecimal doctorAmount = payment.getDoctorAllocationAmount();
        // Under the add-on model the doctor allocation is the full doctor NET fee (100% of NET);
        // the platform commission is calculated on that NET fee and paid on top by the patient.
        PaymentAllocation doctorAllocation = allocations.saveAndFlush(new PaymentAllocation(payment,
                payment.getAppointment(), doctor, payment.getCommissionPolicy(),
                PaymentAllocationType.DOCTOR_EARNING, DOCTOR_NET_SHARE_RATE, doctorAmount));
        BigDecimal debtRepayment = doctorAmount.min(doctorAccount.getOutstandingDebt());
        BigDecimal availableAfter = doctorAccount.getAvailableBalance().add(doctorAmount.subtract(debtRepayment));
        BigDecimal debtAfter = doctorAccount.getOutstandingDebt().subtract(debtRepayment);
        doctorAccount.applyBalances(availableAfter, debtAfter);
        doctorAccounts.save(doctorAccount);
        doctorTransactions.save(new DoctorFinancialTransaction(doctorAccount, payment,
                payment.getAppointment(), DoctorFinancialTransaction.Type.APPOINTMENT_EARNING,
                doctorAmount, availableAfter, debtAfter, "PAYMENT", payment.getId()));
        if (debtRepayment.compareTo(BigDecimal.ZERO) > 0) {
            doctorTransactions.save(new DoctorFinancialTransaction(doctorAccount, payment,
                    payment.getAppointment(), DoctorFinancialTransaction.Type.DEBT_REPAID,
                    debtRepayment, availableAfter, debtAfter, "PAYMENT", payment.getId(), doctorAllocation));
        }

        PlatformFinancialAccount platform = platformAccounts.findByIdForUpdate(PLATFORM_ACCOUNT_ID)
                .orElseThrow(() -> new IllegalStateException("Hamyar platform account is not initialized"));
        BigDecimal commission = payment.getHamyarCommissionAmount();
        BigDecimal platformBalance = platform.getBalance();
        if (debtRepayment.signum() > 0) {
            platformBalance = platformBalance.add(debtRepayment);
            platformTransactions.save(new PlatformFinancialTransaction(platform, payment,
                    payment.getAppointment(), PlatformFinancialTransaction.Type.DOCTOR_CANCELLATION_PENALTY,
                    debtRepayment, platformBalance, "DEBT_COLLECTION", payment.getId()));
        }
        if (commission.signum() > 0) {
            platformBalance = platformBalance.add(commission);
            platformTransactions.save(new PlatformFinancialTransaction(platform, payment,
                    payment.getAppointment(), PlatformFinancialTransaction.Type.APPOINTMENT_COMMISSION,
                    commission, platformBalance, "PAYMENT", payment.getId()));
        }
        platform.applyBalance(platformBalance);
        platformAccounts.save(platform);

        allocations.save(new PaymentAllocation(payment, payment.getAppointment(), doctor,
                payment.getCommissionPolicy(), PaymentAllocationType.HAMYAR_COMMISSION,
                payment.getCommissionRate(), commission));
    }
}
