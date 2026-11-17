package ir.ArkByte.hamyar.appointment.domain;

import java.time.Instant;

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
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.CreationTimestamp;

/**
 * Append-only VIEW or DOWNLOAD access record of a medical document; table {@code document_access_logs}.
 */
@Entity
@Table(name = "document_access_logs")
public class DocumentAccessLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "document_id", nullable = false)
    private MedicalDocument document;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "accessed_by", nullable = false)
    private User accessedBy;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 10)
    private DocumentAccessAction action;

    @CreationTimestamp
    @Column(name = "accessed_at", nullable = false, updatable = false)
    private Instant accessedAt;

    protected DocumentAccessLog() {
    }

    public DocumentAccessLog(MedicalDocument document, User accessedBy, DocumentAccessAction action) {
        this.document = document;
        this.accessedBy = accessedBy;
        this.action = action;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DocumentAccessLog other)) {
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
        return "DocumentAccessLog{id=" + id + ", action=" + action + "}";
    }

    public Long getId() {
        return id;
    }

    public MedicalDocument getDocument() {
        return document;
    }

    public void setDocument(MedicalDocument document) {
        this.document = document;
    }

    public User getAccessedBy() {
        return accessedBy;
    }

    public void setAccessedBy(User accessedBy) {
        this.accessedBy = accessedBy;
    }

    public DocumentAccessAction getAction() {
        return action;
    }

    public void setAction(DocumentAccessAction action) {
        this.action = action;
    }

    public Instant getAccessedAt() {
        return accessedAt;
    }
}
