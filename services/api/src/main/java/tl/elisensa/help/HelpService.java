package tl.elisensa.help;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * The role manuals (owner's request, 19 Nov 2026): one Markdown file per role under resources/help/en, read by the
 * web help pages and turned into PDF by {@link HelpPdf}. English draft first; Tetum and Portuguese to follow.
 */
@Service
public class HelpService {

    /** The roles with a manual, in the order shown. */
    public static final List<String> ROLES = List.of("applicant", "technician", "head", "director", "body", "legal-admin", "system-admin", "public");
    private static final java.util.regex.Pattern IMAGE = java.util.regex.Pattern.compile("[a-z0-9-]+\\.png");

    private final HelpPdf pdf;
    private final Map<String, byte[]> pdfCache = new ConcurrentHashMap<>();

    public HelpService(HelpPdf pdf) {
        this.pdf = pdf;
    }

    public String manual(String role) {
        if (!ROLES.contains(role)) throw new NoSuchElementException("err.helpNotFound");
        return read("help/en/" + role + ".md");
    }

    /** A screenshot used by the manuals (names checked: no path tricks). */
    public byte[] image(String name) {
        if (!IMAGE.matcher(name).matches()) throw new NoSuchElementException("err.helpNotFound");
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("help/img/" + name)) {
            if (in == null) throw new NoSuchElementException("err.helpNotFound");
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The manual as PDF; built once per content (the document id is the content's fingerprint). */
    public byte[] manualPdf(String role) {
        String source = manual(role);
        return pdfCache.computeIfAbsent(role + ":" + source.hashCode(), k -> pdf.render(role, source, this::image));
    }

    private static String read(String path) {
        try (InputStream in = HelpService.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new NoSuchElementException("err.helpNotFound");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
