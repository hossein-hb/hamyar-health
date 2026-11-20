package ir.ArkByte.hamyar.location.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Structured address of a doctor's clinic; table {@code addresses} (phase 3.5).
 *
 * <p>{@code city} is nullable on purpose: the legacy {@code doctors.clinic_address} rows cannot
 * always be mapped to a known city, and inventing one would be worse than leaving it empty (the
 * migration keeps the free-text line instead).</p>
 */
@Entity
@Table(name = "addresses")
public class Address {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY) // DB: ON DELETE SET NULL
    @JoinColumn(name = "city_id")
    private City city;

    @Size(max = 80)
    @Column(name = "district", length = 80)
    private String district;

    /**
     * Case- and space-insensitive form of {@link #district}, maintained by the service. It exists
     * so the "same district" filter can be an indexed equality instead of a per-row expression.
     */
    @Size(max = 80)
    @Column(name = "district_key", length = 80)
    private String districtKey;

    @Size(max = 255)
    @Column(name = "address_line", length = 255)
    private String addressLine;

    @Pattern(regexp = "^[0-9]{10}$", message = "postalCode must be exactly 10 digits")
    @Column(name = "postal_code", length = 10)
    private String postalCode;

    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Address() {
    }

    public Address(City city, String district, String addressLine, String postalCode,
                   BigDecimal latitude, BigDecimal longitude) {
        this.city = city;
        this.district = district;
        this.districtKey = keyOf(district);
        this.addressLine = addressLine;
        this.postalCode = postalCode;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /**
     * Normalises a district name for comparisons: lower case, Arabic/Persian letter folding and
     * every whitespace (including the zero-width non-joiner) removed, so "زعفرانيه", "زعفرانیه"
     * and "Zafaraniyeh " all compare equal.
     */
    public static String keyOf(String district) {
        if (district == null || district.isBlank()) {
            return null;
        }
        String folded = district.replace('ي', 'ی').replace('ك', 'ک').replace('\u200c', ' ');
        StringBuilder key = new StringBuilder(folded.length());
        for (char character : folded.toCharArray()) {
            if (!Character.isWhitespace(character)) {
                key.append(character);
            }
        }
        return key.toString().toLowerCase(Locale.ROOT);
    }

    /** District comparison helper used by the filters. */
    public static String normalize(String district) {
        return keyOf(district);
    }

    /** Human readable single line of the address; empty parts are skipped. */
    public String toSingleLine() {
        List<String> parts = new java.util.ArrayList<>();
        if (city != null) {
            if (city.getProvince() != null) {
                parts.add(city.getProvince().getName());
            }
            parts.add(city.getName());
        }
        if (district != null && !district.isBlank()) {
            parts.add(district);
        }
        if (addressLine != null && !addressLine.isBlank()) {
            parts.add(addressLine);
        }
        return String.join(", ", parts);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Address other)) {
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
        return "Address{id=" + id + ", district=" + district + "}";
    }

    public Long getId() {
        return id;
    }

    public City getCity() {
        return city;
    }

    public void setCity(City city) {
        this.city = city;
    }

    public String getDistrict() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
        this.districtKey = keyOf(district);
    }

    public String getDistrictKey() {
        return districtKey;
    }

    public String getAddressLine() {
        return addressLine;
    }

    public void setAddressLine(String addressLine) {
        this.addressLine = addressLine;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public void setPostalCode(String postalCode) {
        this.postalCode = postalCode;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
