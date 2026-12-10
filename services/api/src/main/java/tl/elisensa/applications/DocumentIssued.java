package tl.elisensa.applications;

import java.util.UUID;

/**
 * Published, in the same transaction, when MOP issues an official document: the construction licence (art. 26,
 * with its site notice, art. 27) or the use licence (art. 43). The licence module archives the PDFs.
 */
public record DocumentIssued(UUID applicationId, Kind kind) {

    public enum Kind { LICENCE, USE_LICENCE }
}
