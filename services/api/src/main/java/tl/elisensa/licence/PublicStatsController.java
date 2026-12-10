package tl.elisensa.licence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public figures for the landing page map (ADR 0030): counts per municipality, nothing else (no references, no names,
 * rule 6). The municipality is read from the first part of the cadastral number using the configured code table,
 * ILLUSTRATIVE until the land and property directorate confirms the codes; unknown codes count as "OTHER".
 */
@RestController
public class PublicStatsController {

    public record Municipality(String code, long licences, long inProgress, long openStopOrders) {}
    public record Stats(Instant asOf, List<Municipality> municipalities, long licences, long inProgress, long openStopOrders) {}

    /** Issued and still running, or completed: the licence exists (DL 9/2022 art. 26). */
    static final String LICENSED = "'LICENCE_ISSUED','WORKS','INSPECTION_REQUESTED','INSPECTION_APPROVED','COMPLETED','EMBARGOED'";
    /** Submitted and being processed, before the licence. */
    static final String IN_PROGRESS = "'SUBMITTED','WAITING_APPLICANT','CONSULTATIONS','PRELIM_APPROVED','TECH_REVIEW','LICENCE_APPROVED'";

    private final JdbcTemplate jdbc;
    private final List<String> codes;

    public PublicStatsController(JdbcTemplate jdbc, @Value("${elisensa.municipality-codes}") List<String> codes) {
        this.jdbc = jdbc;
        this.codes = List.copyOf(codes);
    }

    @GetMapping("/api/public/stats")
    public ResponseEntity<Stats> stats() {
        Map<String, long[]> by = new LinkedHashMap<>();
        for (String c : codes) by.put(c, new long[3]);
        by.put("OTHER", new long[3]);
        add(by, 0, "select upper(split_part(parcel_cadastral_id, '-', 1)) m, count(*) n from application where status in (" + LICENSED + ") group by 1");
        add(by, 1, "select upper(split_part(parcel_cadastral_id, '-', 1)) m, count(*) n from application where status in (" + IN_PROGRESS + ") group by 1");
        add(by, 2, "select upper(split_part(parcel_cadastral_id, '-', 1)) m, count(*) n from enforcement_case where status in ('STOP_ORDERED','CONFIRMED','DECIDED') group by 1");
        List<Municipality> list = new ArrayList<>();
        long[] total = new long[3];
        by.forEach((code, n) -> {
            list.add(new Municipality(code, n[0], n[1], n[2]));
            for (int i = 0; i < 3; i++) total[i] += n[i];
        });
        // aggregate public figures: a short cache is fine and spares the database on a busy front page
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofMinutes(5)).cachePublic())
                .body(new Stats(Instant.now(), list, total[0], total[1], total[2]));
    }

    private void add(Map<String, long[]> by, int column, String sql) {
        jdbc.query(sql, rs -> {
            String m = rs.getString("m");
            long[] row = by.containsKey(m) ? by.get(m) : by.get("OTHER");
            row[column] += rs.getLong("n");
        });
    }
}
