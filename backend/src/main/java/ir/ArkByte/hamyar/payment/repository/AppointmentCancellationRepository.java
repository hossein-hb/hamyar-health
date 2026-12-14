package ir.ArkByte.hamyar.payment.repository;

import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentCancellationRepository extends JpaRepository<AppointmentCancellation, Long> {
    Optional<AppointmentCancellation> findByAppointmentId(Long appointmentId);

    boolean existsByAppointmentId(Long appointmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AppointmentCancellation c where c.appointment.id = :appointmentId")
    Optional<AppointmentCancellation> findByAppointmentIdForUpdate(@Param("appointmentId") Long appointmentId);

}
