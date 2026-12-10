package tl.elisensa.admin;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Where user accounts live (Keycloak in every environment; a fake in the tests). e-Lisensa never stores passwords:
 * it asks the directory to create accounts, set roles, enable / disable them and set a one-time password (ADR 0028).
 */
public interface IdentityDirectory {

    record User(String id, String username, String firstName, String lastName, String email, boolean enabled,
                Instant createdAt, Set<String> roles) {}

    record Page(int total, List<User> users) {}

    record NewUser(String username, String firstName, String lastName, String email) {}

    Page users(String search, int first, int max);

    User user(String id);

    /** Creates the account with a temporary password the person must change at first login; returns its id. */
    String create(NewUser user, String temporaryPassword);

    /** Sets exactly these realm roles among the managed ones (others are left alone). */
    void setRoles(String id, Set<String> roles, Set<String> managed);

    void setEnabled(String id, boolean enabled);

    void resetPassword(String id, String temporaryPassword);

    /** True when the directory answers (system status). */
    boolean healthy();
}
