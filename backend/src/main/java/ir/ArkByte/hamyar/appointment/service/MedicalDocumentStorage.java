package ir.ArkByte.hamyar.appointment.service;

/**
 * Private object storage of medical document bytes.
 *
 * <p>Implementations generate opaque storage keys from trusted server input only and never expose
 * physical paths to callers. The metadata table keeps the key; API responses never include it.</p>
 */
public interface MedicalDocumentStorage {

    /** Stores the bytes and returns a new opaque storage key. */
    String store(Long appointmentId, byte[] content);

    /** Loads the stored bytes of a key previously returned by {@link #store}. */
    byte[] load(String storageKey);

    /** Removes the stored object if it exists; used to clean up failed uploads. */
    void delete(String storageKey);
}
