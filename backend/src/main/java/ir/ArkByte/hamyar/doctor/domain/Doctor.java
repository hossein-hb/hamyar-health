package ir.ArkByte.hamyar.doctor.domain;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Doctor profile attached to a user account, including admin verification; table {@code doctors}.
 */
@Entity
@Table(name = "doctors")
@Getter
@Setter
public class Doctor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true) // DB: ON DELETE RESTRICT
    private User user;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "specialty_id", nullable = false)
    private Specialty specialty;

    @NotBlank
    @Size(max = 50)
    @Column(name = "license_number", nullable = false, length = 50)
    private String licenseNumber;

    @Column(name = "bio", columnDefinition = "text")
    private String bio;

    /** Legacy free-text address; kept so the existing API contract keeps working. */
    @Column(name = "clinic_address", columnDefinition = "text")
    private String clinicAddress;

    /** Structured clinic address (phase 3.5); its coordinates feed the nearby search. */
    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "address_id")
    private Address address;

    /** All saved addresses of this doctor (stage 1: Doctor 1-N Address). */
    @OneToMany(mappedBy = "doctor", fetch = FetchType.LAZY)
    private List<Address> addresses = new ArrayList<>();

    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "fee_in_person", precision = 19, scale = 2)
    private BigDecimal feeInPerson;

    @Column(name = "fee_virtual", precision = 19, scale = 2)
    private BigDecimal feeVirtual;

    @Column(name = "is_accepting_bookings", nullable = false)
    private boolean isAcceptingBookings = true;        // DB default TRUE

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private DoctorVerificationStatus verificationStatus = DoctorVerificationStatus.PENDING; // DB default PENDING

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Size(max = 500)
    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Optimistic lock: concurrent profile edits surface as 409 instead of a lost update. */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Doctor() {
    }

    public Doctor(User user, Specialty specialty, String licenseNumber) {
        this.user = user;
        this.specialty = specialty;
        this.licenseNumber = licenseNumber;
    }

    /** Keeps the owning side of the address link in sync with the legacy one-to-one column. */
    public void setAddress(Address address) {
        this.address = address;
        if (address != null) {
            address.setDoctor(this);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Doctor other)) {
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
        return "Doctor{id=" + id + ", verificationStatus=" + verificationStatus + "}";
    }




























}
