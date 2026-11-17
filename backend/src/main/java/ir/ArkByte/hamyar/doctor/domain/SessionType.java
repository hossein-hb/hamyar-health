package ir.ArkByte.hamyar.doctor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.Immutable;

/**
 * Session type lookup row (IN_PERSON, VIRTUAL, BOTH); immutable reference table {@code session_types}.
 */
@Entity
@Table(name = "session_types")
@Immutable
public class SessionType {

    @Id
    @NotBlank
    @Size(max = 20)
    @Column(name = "code", nullable = false, length = 20)
    private String code;

    @NotBlank
    @Size(max = 40)
    @Column(name = "display_name", nullable = false, length = 40)
    private String displayName;

    protected SessionType() {
    }

    public SessionType(String code, String displayName) {
        this.code = code;
        this.displayName = displayName;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SessionType other)) {
            return false;
        }
        return code != null && code.equals(other.code);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "SessionType{code=" + code + "}";
    }

    public String getCode() {
        return code;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }
}
