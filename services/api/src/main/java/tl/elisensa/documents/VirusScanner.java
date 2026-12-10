package tl.elisensa.documents;

/**
 * Scans a file before it is stored. Implementations fail closed: if they cannot scan, they throw
 * {@link tl.elisensa.shared.ServiceUnavailableException} ("err.scanUnavailable") and the file is refused.
 */
public interface VirusScanner {

    /** @return null when clean, otherwise the name of what was found */
    String findThreat(byte[] content);

    /** True when the scanner answers (system status, ADR 0028). */
    default boolean healthy() { return true; }
}
