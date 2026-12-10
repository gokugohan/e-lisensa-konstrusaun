package tl.elisensa.shared;

import java.util.List;

/** Required documents are missing (R8). Answered as 409 "err.documentsMissing" with the missing types listed. */
public class MissingDocumentsException extends RuntimeException {

    private final List<String> missing;

    public MissingDocumentsException(List<String> missing) {
        super("err.documentsMissing");
        this.missing = List.copyOf(missing);
    }

    public List<String> missing() {
        return missing;
    }
}
