package ir.ArkByte.hamyar.common.web;

import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * Authenticated caller as resolved by the JWT filter: the user id and the role carried by the
 * access token, never any personal data (ERD D15).
 *
 * <p>Controllers receive it with {@code @AuthenticationPrincipal} and pass the id/role to the
 * services, which therefore never touch the security context. It is deliberately a plain class, not
 * a record: the DTO naming rule of the project applies to records only and this is not a payload.
 * </p>
 */
public final class HamyarPrincipal {

    private final Long id;
    private final RoleName role;

    public HamyarPrincipal(Long id, RoleName role) {
        this.id = id;
        this.role = role;
    }

    public Long id() {
        return id;
    }

    public RoleName role() {
        return role;
    }

    /** Whether the caller holds the given role. */
    public boolean hasRole(RoleName expected) {
        return role == expected;
    }
}
