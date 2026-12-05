package ir.ArkByte.hamyar.appointment.domain;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * One free-text line of a prescription; table {@code prescription_items}.
 */
@Entity
@Table(name = "prescription_items")
@Getter
@Setter
public class PrescriptionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "prescription_id", nullable = false)
    private Prescription prescription;

    @NotBlank
    @Size(max = 150)
    @Column(name = "medication_name", nullable = false, length = 150)
    private String medicationName;

    @NotBlank
    @Size(max = 100)
    @Column(name = "dosage", nullable = false, length = 100)
    private String dosage;

    @NotBlank
    @Size(max = 100)
    @Column(name = "frequency", nullable = false, length = 100)
    private String frequency;

    @Size(max = 100)
    @Column(name = "duration", length = 100)
    private String duration;

    @Column(name = "instructions", columnDefinition = "text")
    private String instructions;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PrescriptionItem() {
    }

    public PrescriptionItem(Prescription prescription, String medicationName, String dosage, String frequency) {
        this.prescription = prescription;
        this.medicationName = medicationName;
        this.dosage = dosage;
        this.frequency = frequency;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PrescriptionItem other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "PrescriptionItem{id=" + id + ", medicationName=" + medicationName + "}";
    }















}
