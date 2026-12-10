package tl.elisensa.documents;

import java.io.InputStream;

/** Where document bytes live. Keys are opaque (no names, numbers or other personal data). */
public interface DocumentStore {

    void put(String key, byte[] content, String contentType);

    InputStream get(String key);

    /** Removes an object (used when the transaction that stored it rolls back). */
    void delete(String key);

    /** True when the store answers (system status, ADR 0028). */
    default boolean healthy() { return true; }

    /**
     * Stores an object as part of the current database transaction: if that transaction rolls back, the object is
     * removed again, so no file is left without its database row. Outside a transaction it is a plain put.
     */
    default void putInTransaction(String key, byte[] content, String contentType) {
        put(key, content, contentType);
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCompletion(int status) {
                            if (status == STATUS_ROLLED_BACK) {
                                try {
                                    delete(key);
                                } catch (RuntimeException ignored) {
                                    // best effort; a later clean-up can find objects without a row
                                }
                            }
                        }
                    });
        }
    }
}
