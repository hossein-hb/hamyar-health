package ir.ArkByte.hamyar.video.service;

/**
 * The participant identifiers and the edge of one JOIN or LEAVE event.
 *
 * <p>The handler builds it from the verified payload; the service stores it. {@code join} selects
 * which edge of the connection the event carries, and {@code eventTs} is the JaaS {@code timestamp}
 * in Unix milliseconds, so no decision depends on the arrival order of the deliveries.</p>
 *
 * <p>{@code jaasUserId} is the raw {@code data.id} of the event, documented as the {@code userId} of
 * the JWT. It is kept as text and is not parsed here: the identity resolver decides whether it names
 * a party of the bound appointment. It never takes part in the connection identity, so a reconnect
 * with another token stays the same row.</p>
 *
 * <p>{@code disconnectReason} is the documented {@code data.disconnectReason} and may be null when
 * JaaS sent none. {@code data.email} and {@code data.name} are not part of this record on purpose:
 * they describe a person and are not verified.</p>
 */
public record JaasParticipantEdge(String jaasSessionId,
                                  String participantId,
                                  String participantJid,
                                  String jaasUserId,
                                  String disconnectReason,
                                  boolean join,
                                  long eventTs) {
}
