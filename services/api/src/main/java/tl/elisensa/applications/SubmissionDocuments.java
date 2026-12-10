package tl.elisensa.applications;

/**
 * Checks that the required documents of a stage are in before the case moves on (DL 9/2022 arts. 10(2), 17).
 * Implemented by the documents module, so applications does not depend on it.
 */
public interface SubmissionDocuments {

    /** @throws tl.elisensa.shared.MissingDocumentsException listing what is still missing */
    void requireComplete(Application application, String regime, int stage);
}
