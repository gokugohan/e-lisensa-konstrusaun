package tl.elisensa.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * ADR 0034, OWASP A03: SQL is never built by concatenating values. Every query uses bound parameters ("?" or
 * ":name") or JPA. A query string followed by "+" fails this test, unless the file is listed below with the reason the
 * concatenated parts are constants.
 */
class SqlInjectionGuardTest {

    /** SQL text that is concatenated: `"select ... " +` or `+ " where ..."` inside a JDBC / JPA call. */
    private static final Pattern CONCAT = Pattern.compile(
            "(query|queryForObject|queryForList|update|execute|batchUpdate|createNativeQuery|createQuery)\\s*\\([^;]*\"\\s*\\+",
            Pattern.DOTALL);

    /** Reviewed exceptions: only constants are concatenated there. */
    private static final Map<String, String> REVIEWED = Map.of(
            "AdminService.java", "audit(): a constant UNION and WHERE fragments from a fixed list; every value is a bound :parameter, source is whitelisted",
            "PublicStatsController.java", "stats(): constant status lists; no input at all");

    @Test
    void noSqlIsBuiltFromValues() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                if (REVIEWED.containsKey(f.getFileName().toString())) continue;
                String src = Files.readString(f);
                for (String statement : src.split(";")) {
                    if (CONCAT.matcher(statement + ";").find() && statement.toLowerCase().matches("(?s).*\"\\s*(select|insert|update|delete|with)\\b.*")) {
                        offenders.add(f + ": " + statement.strip().lines().findFirst().orElse(""));
                    }
                }
            }
        }
        assertThat(offenders).as("concatenated SQL: use bound parameters").isEmpty();
    }

    @Test
    void theGuardCatchesTheMistakeItIsFor() {
        String bad = "jdbc.query(\"select * from application where reference = '\" + reference + \"'\", mapper);";
        assertThat(CONCAT.matcher(bad).find()).isTrue();
        String good = "jdbc.query(\"select * from application where reference = ?\", mapper, reference);";
        assertThat(CONCAT.matcher(good).find()).isFalse();
    }
}
