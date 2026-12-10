package tl.elisensa.documents;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FileTypeTest {

    @Test
    void recognisesTypesFromTheirBytes_notTheirNames() {
        assertThat(FileType.detect("%PDF-1.7\n...".getBytes(StandardCharsets.US_ASCII))).contains(FileType.PDF);
        assertThat(FileType.detect(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0})).contains(FileType.PNG);
        assertThat(FileType.detect(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0})).contains(FileType.JPEG);
        // A Windows program renamed to .pdf is still a program.
        assertThat(FileType.detect(new byte[] {'M', 'Z', (byte) 0x90, 0})).isEmpty();
        assertThat(FileType.detect(new byte[] {'%', 'P'})).isEmpty();
    }

    @Test
    void storedNamesLoseFoldersAndOddCharacters_andTakeTheRealExtension() {
        assertThat(DocumentService.safeName("C:\\Users\\ana\\Planta kadastrál.pdf", FileType.PDF)).isEqualTo("Planta kadastrál.pdf");
        assertThat(DocumentService.safeName("../../etc/passwd", FileType.PDF)).isEqualTo("passwd.pdf");
        assertThat(DocumentService.safeName("photo.exe", FileType.JPEG)).isEqualTo("photo.jpg");
        assertThat(DocumentService.safeName("<script>.png", FileType.PNG)).isEqualTo("_script_.png");
        assertThat(DocumentService.safeName(null, FileType.PDF)).isEqualTo("document.pdf");
    }
}
