package tl.elisensa.documents;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** A file stored inside a transaction that rolls back is removed again: no file without its database row. */
class DocumentStoreRollbackTest {

    final Map<String, byte[]> files = new HashMap<>();
    final DocumentStore store = new DocumentStore() {
        @Override public void put(String key, byte[] content, String contentType) { files.put(key, content); }
        @Override public InputStream get(String key) { throw new UnsupportedOperationException(); }
        @Override public void delete(String key) { files.remove(key); }
    };

    @AfterEach
    void clear() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
    }

    private void finish(int status) {
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(status));
    }

    @Test
    void rolledBack_theFileIsRemoved() {
        TransactionSynchronizationManager.initSynchronization();
        store.putInTransaction("k1", new byte[] {1}, "application/pdf");
        assertThat(files).containsKey("k1");
        finish(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertThat(files).doesNotContainKey("k1");
    }

    @Test
    void committed_theFileStays() {
        TransactionSynchronizationManager.initSynchronization();
        store.putInTransaction("k2", new byte[] {1}, "application/pdf");
        finish(TransactionSynchronization.STATUS_COMMITTED);
        assertThat(files).containsKey("k2");
    }
}
