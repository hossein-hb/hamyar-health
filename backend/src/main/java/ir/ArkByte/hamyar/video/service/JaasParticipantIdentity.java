package ir.ArkByte.hamyar.video.service;

import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * The verified Hamyar identity of one JaaS participant connection.
 *
 * <p>{@code userId} is the id of a party of the appointment, taken from the appointment row, and
 * {@code role} says which party: {@link RoleName#DOCTOR} or {@link RoleName#PATIENT}. The role is the
 * role in this appointment, not the account role of the user.</p>
 *
 * <p>The resolver returns this type only when the participant's JWT user id equals one of the two
 * ids of the bound appointment. It never returns a guess, and it never returns
 * {@link RoleName#ADMIN}.</p>
 */
public record JaasParticipantIdentity(Long userId, RoleName role) {
}
