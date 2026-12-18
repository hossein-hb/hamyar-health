package ir.ArkByte.hamyar.appointment.service;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Shared rollback cleanup for private document uploads.
 *
 * <p>A stored object is removed only when the transaction explicitly rolled back. A committed
 * transaction keeps it, and an unknown outcome keeps it as well because the metadata row may
 * already have committed.</p>
 */
public final class DocumentUploadCleanup {

    private DocumentUploadCleanup() {
    }

    public static void registerRollbackCleanup(MedicalDocumentStorage storage, String storageKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                    storage.delete(storageKey);
                }
            }
        });
    }
}
