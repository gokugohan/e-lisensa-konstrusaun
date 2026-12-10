package tl.elisensa.shared;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;

/** Drawing helpers shared by the official documents (licence, site notice, use licence, stop-order notice). */
public final class PdfKit {

    private PdfKit() {}

    public static void watermark(PDPageContentStream c, PDType1Font bold, float w, float h) throws IOException {
        PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
        gs.setNonStrokingAlphaConstant(0.12f);
        c.saveGraphicsState();
        c.setGraphicsStateParameters(gs);
        c.setNonStrokingColor(0.8f, 0f, 0f);
        c.beginText();
        c.setFont(bold, 96);
        c.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(45), w * 0.16f, h * 0.22f));
        c.showText("SPECIMEN");
        c.endText();
        c.restoreGraphicsState();
    }

    /** QR code drawn as vector squares (sharp at any print size). */
    public static void qr(PDPageContentStream c, String text, float x, float y, float size)
            throws WriterException, IOException {
        BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
                Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0));
        float cell = size / m.getWidth();
        c.setNonStrokingColor(0f, 0f, 0f);
        for (int row = 0; row < m.getHeight(); row++) {
            for (int col = 0; col < m.getWidth(); col++) {
                if (m.get(col, row)) c.addRect(x + col * cell, y + size - (row + 1) * cell, cell, cell);
            }
        }
        c.fill();
    }

    /** Writes lines top-down. */
    public static final class Writer {
        private final PDPageContentStream c;
        private final float x;
        private float y;

        public Writer(PDPageContentStream c, float x, float y) {
            this.c = c;
            this.x = x;
            this.y = y;
        }

        public void line(PDType1Font f, float size, String text) throws IOException {
            c.beginText();
            c.setFont(f, size);
            c.newLineAtOffset(x, y);
            c.showText(text);
            c.endText();
            y -= size * 1.4f;
        }

        public void field(PDType1Font label, PDType1Font value, String name, String v) throws IOException {
            c.beginText();
            c.setFont(label, 9);
            c.newLineAtOffset(x, y);
            c.showText(name);
            c.endText();
            c.beginText();
            c.setFont(value, 11);
            c.newLineAtOffset(x + 210, y);
            c.showText(v == null ? "—" : v);
            c.endText();
            y -= 18;
        }

        public void wrapped(PDType1Font f, float size, String text, float width) throws IOException {
            StringBuilder lineBuf = new StringBuilder();
            List<String> lines = new ArrayList<>();
            for (String word : text.split("\\s+")) {
                String candidate = lineBuf.isEmpty() ? word : lineBuf + " " + word;
                if (f.getStringWidth(candidate) / 1000 * size > width && !lineBuf.isEmpty()) {
                    lines.add(lineBuf.toString());
                    lineBuf = new StringBuilder(word);
                } else {
                    lineBuf = new StringBuilder(candidate);
                }
            }
            if (!lineBuf.isEmpty()) lines.add(lineBuf.toString());
            for (String l : lines) line(f, size, l);
        }

        public void gap(float g) {
            y -= g;
        }
    }
}
