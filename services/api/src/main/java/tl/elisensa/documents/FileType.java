package tl.elisensa.documents;

import java.util.Optional;

/**
 * Accepted file types, recognised from the file's first bytes (never from the name or the browser's claim).
 * PDF for drawings and declarations; JPEG and PNG for scans and photos of paper documents.
 */
public enum FileType {
    PDF("application/pdf", new byte[] {'%', 'P', 'D', 'F', '-'}),
    PNG("image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}),
    JPEG("image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});

    public final String contentType;
    private final byte[] magic;

    FileType(String contentType, byte[] magic) {
        this.contentType = contentType;
        this.magic = magic;
    }

    public static Optional<FileType> detect(byte[] content) {
        for (FileType t : values()) {
            if (content.length >= t.magic.length) {
                boolean match = true;
                for (int i = 0; i < t.magic.length && match; i++) match = content[i] == t.magic[i];
                if (match) return Optional.of(t);
            }
        }
        return Optional.empty();
    }
}
