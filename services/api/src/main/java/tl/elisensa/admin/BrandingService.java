package tl.elisensa.admin;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import javax.imageio.ImageIO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.documents.FileType;
import tl.elisensa.documents.VirusScanner;
import tl.elisensa.security.Caller;

/**
 * General settings (ADR 0031): the application name, organisation line, support contacts and logo, changed by the
 * system administrator, read by everyone (the public header shows them). Every change goes to the admin trail.
 * A logo must be PNG or JPEG (no SVG: it can carry scripts), is virus-checked, and is re-encoded as a PNG of at most
 * 512 px, which also drops any metadata in the file.
 */
@Service
public class BrandingService {

    static final int MAX_LOGO_BYTES = 1_000_000;
    static final int MAX_LOGO_PX = 512;

    public record Branding(String appName, String orgLine, String supportEmail, String supportPhone, boolean customLogo, int logoVersion) {}

    private final JdbcTemplate jdbc;
    private final AdminEventRepository events;
    private final VirusScanner scanner;
    private final Clock clock;

    BrandingService(JdbcTemplate jdbc, AdminEventRepository events, VirusScanner scanner, Clock clock) {
        this.jdbc = jdbc;
        this.events = events;
        this.scanner = scanner;
        this.clock = clock;
    }

    /** Public: what the header and footer show. */
    public Branding get() {
        return jdbc.queryForObject("select app_name, org_line, support_email, support_phone, logo is not null as custom, logo_version from branding where id = 1",
                (rs, i) -> new Branding(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getBoolean(5), rs.getInt(6)));
    }

    /** The custom logo, or null when the default is in use. */
    public byte[] logo() {
        return jdbc.query("select logo from branding where id = 1", rs -> rs.next() ? rs.getBytes(1) : null);
    }

    @Transactional
    public Branding update(String appName, String orgLine, String supportEmail, String supportPhone, Caller caller, String actorName) {
        require(caller);
        if (appName == null || appName.isBlank() || appName.strip().length() > 60) throw new IllegalArgumentException("err.admin.appName");
        String email = blankToNull(supportEmail);
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw new IllegalArgumentException("err.admin.email");
        String phone = blankToNull(supportPhone);
        if (phone != null && !phone.matches("[+0-9 ()-]{5,40}")) throw new IllegalArgumentException("err.admin.phone");
        Branding before = get();
        jdbc.update("update branding set app_name = ?, org_line = ?, support_email = ?, support_phone = ?, updated_at = ?, updated_by = ? where id = 1",
                appName.strip(), blankToNull(orgLine), email, phone, java.sql.Timestamp.from(Instant.now(clock)), caller.subject());
        Branding after = get();
        events.save(new AdminEvent(Instant.now(clock), caller.subject(), actorName, "SETTINGS_CHANGED", "branding",
                changes(before, after)));
        return after;
    }

    @Transactional
    public Branding setLogo(byte[] content, Caller caller, String actorName) {
        require(caller);
        if (content == null || content.length == 0 || content.length > MAX_LOGO_BYTES) throw new IllegalArgumentException("err.admin.logoSize");
        FileType type = FileType.detect(content).filter(t -> t != FileType.PDF)
                .orElseThrow(() -> new IllegalArgumentException("err.admin.logoType"));
        if (scanner.findThreat(content) != null) throw new IllegalArgumentException("err.fileInfected");
        byte[] png = normalise(content);
        jdbc.update("update branding set logo = ?, logo_version = logo_version + 1, updated_at = ?, updated_by = ? where id = 1",
                png, java.sql.Timestamp.from(Instant.now(clock)), caller.subject());
        events.save(new AdminEvent(Instant.now(clock), caller.subject(), actorName, "LOGO_CHANGED", "branding", type.name()));
        return get();
    }

    @Transactional
    public Branding resetLogo(Caller caller, String actorName) {
        require(caller);
        jdbc.update("update branding set logo = null, logo_version = logo_version + 1, updated_at = ?, updated_by = ? where id = 1",
                java.sql.Timestamp.from(Instant.now(clock)), caller.subject());
        events.save(new AdminEvent(Instant.now(clock), caller.subject(), actorName, "LOGO_RESET", "branding", null));
        return get();
    }

    /** Decodes the pixels and writes a fresh PNG, at most 512 px on its longer side (no metadata carried over). */
    static byte[] normalise(byte[] content) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(content));
            if (img == null) throw new IllegalArgumentException("err.admin.logoType");
            int w = img.getWidth(), h = img.getHeight();
            double scale = Math.min(1.0, (double) MAX_LOGO_PX / Math.max(w, h));
            int nw = Math.max(1, (int) Math.round(w * scale)), nh = Math.max(1, (int) Math.round(h * scale));
            BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
            var g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(img, 0, 0, nw, nh, null);
            g.dispose();
            var buf = new ByteArrayOutputStream();
            ImageIO.write(out, "png", buf);
            return buf.toByteArray();
        } catch (IOException e) {
            throw new IllegalArgumentException("err.admin.logoType");
        }
    }

    private static String changes(Branding a, Branding b) {
        var out = new java.util.ArrayList<String>();
        if (!java.util.Objects.equals(a.appName(), b.appName())) out.add("appName");
        if (!java.util.Objects.equals(a.orgLine(), b.orgLine())) out.add("orgLine");
        if (!java.util.Objects.equals(a.supportEmail(), b.supportEmail())) out.add("supportEmail");
        if (!java.util.Objects.equals(a.supportPhone(), b.supportPhone())) out.add("supportPhone");
        return out.isEmpty() ? "-" : String.join(", ", out);
    }

    private static void require(Caller caller) {
        if (!caller.systemAdmin()) throw new AccessDeniedException("err.forbidden");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
