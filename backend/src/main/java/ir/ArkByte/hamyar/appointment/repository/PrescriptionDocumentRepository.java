package ir.ArkByte.hamyar.appointment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.PrescriptionDocument;

/**
 * Persistence access for {@link PrescriptionDocument} metadata rows.
 *
 * <p>Every single-document read is scoped to the patient or assigned doctor of the owning
 * appointment, so ownership cannot be bypassed by a client-supplied id.</p>
 */
@Repository
public interface PrescriptionDocumentRepository extends JpaRepository<PrescriptionDocument, Long> {

    @EntityGraph(attributePaths = {"appointment", "uploadedBy"})
    List<PrescriptionDocument> findByAppointmentIdOrderByUploadedAtAscIdAsc(Long appointmentId);

    /** Quota check: number of prescription documents already attached to one appointment. */
    long countByAppointmentId(Long appointmentId);

    /** Only the appointment's patient or its assigned doctor can read a prescription document. */
    @EntityGraph(attributePaths = {"appointment", "appointment.patient", "appointment.doctor",
            "appointment.doctor.user", "uploadedBy"})
    @Query("""
            select d
              from PrescriptionDocument d
             where d.id = :id
               and (d.appointment.patient.id = :userId
                    or d.appointment.doctor.user.id = :userId)
            """)
    Optional<PrescriptionDocument> findByIdForParty(@Param("id") Long id,
                                                    @Param("userId") Long userId);
}
