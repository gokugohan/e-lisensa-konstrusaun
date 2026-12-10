package tl.elisensa;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Every message key the API sends (errors, validation, history events, notifications) exists in the web app's
 * Tetum, Portuguese and English texts; otherwise the screen shows the raw key.
 */
class MessageKeysTest {

    private static final Pattern KEY = Pattern.compile("\"((?:enf\\.ev|ev|notif|err|val)\\.[A-Za-z_.]+)\"");

    static Set<String> serverKeys() throws IOException {
        Set<String> keys = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                var m = KEY.matcher(Files.readString(f));
                while (m.find()) {
                    if (!m.group(1).endsWith(".")) keys.add(m.group(1)); // a trailing dot is a prefix built at run time
                }
            }
        }
        return keys;
    }

    @ParameterizedTest
    @ValueSource(strings = {"tet", "pt", "en"})
    void everyServerKeyIsTranslated(String lang) throws IOException {
        Set<String> keys = serverKeys();
        assertThat(keys).hasSizeGreaterThan(100);
        Map<String, String> texts = JsonMapper.builder().build().readValue(
                Path.of("../../apps/web/src/locales/" + lang + ".json").toFile(), new TypeReference<Map<String, String>>() {});
        assertThat(keys.stream().filter(k -> !texts.containsKey(k)).toList()).as("keys missing in " + lang).isEmpty();
    }
}
