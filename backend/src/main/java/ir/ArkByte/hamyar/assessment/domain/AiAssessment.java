package ir.ArkByte.hamyar.assessment.domain;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.user.domain.User;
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
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.CreationTimestamp;

/**
 * Educational, non-diagnostic symptom assessment requested by a user; table {@code ai_assessments}.
 */
@Entity
@Table(name = "ai_assessments")
@Getter
@Setter
public class AiAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE CASCADE
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotBlank
    @Column(name = "symptom_text", nullable = false, columnDefinition = "text")
    private String symptomText;

    @ManyToOne(fetch = FetchType.LAZY) // DB: ON DELETE SET NULL
    @JoinColumn(name = "recommended_specialty_id")
    private Specialty recommendedSpecialty;

    @Column(name = "is_emergency", nullable = false)
    private boolean isEmergency = false;              // DB default FALSE

    @Min(1)
    @Max(5)
    @Column(name = "usefulness_rating")
    private Short usefulnessRating;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "engine", nullable = false, length = 15)
    private AssessmentEngine engine;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AiAssessment() {
    }

    public AiAssessment(User user, String symptomText, AssessmentEngine engine) {
        this.user = user;
        this.symptomText = symptomText;
        this.engine = engine;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AiAssessment other)) {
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
        return "AiAssessment{id=" + id + ", isEmergency=" + isEmergency + ", engine=" + engine + "}";
    }














}
