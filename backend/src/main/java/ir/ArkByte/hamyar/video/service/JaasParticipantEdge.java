package ir.ArkByte.hamyar.video.service;

/**
 * The participant identifiers and the edge of one JOIN or LEAVE event.
 *
 * <p>The handler builds it from the verified payload; the service stores it. {@code join} selects
 * which edge of the connection the event carries, and {@code eventTs} is the JaaS {@code timestamp}
 * in Unix milliseconds, so no decision depends on the arrival order of the deliveries.</p>
 *
 * <p>{@code disconnectReason} is the documented {@code data.disconnectReason} and may be null when
 * JaaS sent none. {@code data.id} (the JWT user id), {@code data.email} and {@code data.name} are
 * not part of this record on purpose: they describe a person, not a connection.</p>
 */
public record JaasParticipantEdge(String jaasSessionId,
                                  String participantId,
                                  String participantJid,
                                  String disconnectReason,
                                  boolean join,
                                  long eventTs) {
}
