// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

public class AddRecipeImportHelperCharsetTest {

    private static final Charset ISO_8859_1 = Charset.forName("ISO-8859-1");
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    @Test
    public void contentTypeIso88591SpanishDecodesWithoutMojibake() {
        String title = "¡Hola! ¿Cómo estás? ñandú";
        byte[] bytes = ("<html><head><title>" + title + "</title></head></html>")
                .getBytes(ISO_8859_1);

        String decoded = AddRecipeImportHelper.decodeResponseBody(
                bytes, "text/html; charset=ISO-8859-1");

        assertEquals("<html><head><title>" + title + "</title></head></html>", decoded);
        assertFalse(decoded.contains("\uFFFD"));
    }

    @Test
    public void contentTypeWindows1252SmartQuotesAndEuroDecode() {
        // 0x93/0x94 are curly quotes and 0x80 is the euro sign in windows-1252; all three
        // are control characters in ISO-8859-1 and invalid standalone UTF-8.
        byte[] bytes = new byte[]{
                (byte) 0x93, 's', 'a', 'l', 's', 'a', (byte) 0x94, ' ', (byte) 0x80, '5'
        };

        assertEquals(
                "\u201Csalsa\u201D \u20AC5",
                AddRecipeImportHelper.decodeResponseBody(bytes, "text/html;charset=windows-1252"));
    }

    @Test
    public void quotedUpperCaseContentTypeCharsetIsAccepted() {
        String title = "हिंदी खाना";
        byte[] bytes = title.getBytes(StandardCharsets.UTF_8);

        assertEquals(
                title,
                AddRecipeImportHelper.decodeResponseBody(bytes, "text/html; Charset=\"UTF-8\""));
    }

    @Test
    public void metaCharsetUsedWhenHeaderHasNoCharset() {
        String title = "¿Cómo estás?";
        byte[] bytes = ("<html><head><META CHARSET='ISO-8859-1'><title>" + title
                + "</title></head></html>").getBytes(ISO_8859_1);

        String decoded = AddRecipeImportHelper.decodeResponseBody(bytes, "text/html");

        assertEquals(
                "<html><head><META CHARSET='ISO-8859-1'><title>" + title + "</title></head></html>",
                decoded);
    }

    @Test
    public void metaHttpEquivCharsetUsedWhenHeaderMissing() {
        String title = "“salsa” €5";
        String html = "<html><head>"
                + "<meta content=\"text/html; charset=windows-1252\" http-equiv=\"Content-Type\">"
                + "<title>" + title + "</title></head></html>";
        byte[] bytes = html.getBytes(WINDOWS_1252);

        assertEquals(html, AddRecipeImportHelper.decodeResponseBody(bytes, null));
    }

    @Test
    public void contentTypeCharsetWinsOverMetaCharset() {
        String title = "¿Cómo estás?";
        String html = "<html><head><meta charset=\"ISO-8859-1\"><title>" + title
                + "</title></head></html>";
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);

        assertEquals(
                html,
                AddRecipeImportHelper.decodeResponseBody(bytes, "text/html; charset=utf-8"));
    }

    @Test
    public void invalidHeaderCharsetFallsBackToMetaThenUtf8() {
        String title = "¿Cómo estás?";
        String html = "<html><head><meta charset=\"ISO-8859-1\"><title>" + title
                + "</title></head></html>";

        assertEquals(
                html,
                AddRecipeImportHelper.decodeResponseBody(
                        html.getBytes(ISO_8859_1), "text/html; charset=not-a-real-charset"));

        String hindi = "मराठी जेवण";
        assertEquals(
                hindi,
                AddRecipeImportHelper.decodeResponseBody(
                        hindi.getBytes(StandardCharsets.UTF_8),
                        "text/html; charset=!!!bogus!!!"));
    }

    @Test
    public void noDeclaredCharsetDefaultsToUtf8() {
        String title = "हिंदी खाना / मराठी जेवण / ¿Cómo estás?";

        assertEquals(
                title,
                AddRecipeImportHelper.decodeResponseBody(
                        title.getBytes(StandardCharsets.UTF_8), "application/json"));
    }

    @Test
    public void utf8BomIsStripped() {
        byte[] title = "हिंदी खाना".getBytes(StandardCharsets.UTF_8);
        byte[] bytes = new byte[title.length + 3];
        bytes[0] = (byte) 0xEF;
        bytes[1] = (byte) 0xBB;
        bytes[2] = (byte) 0xBF;
        System.arraycopy(title, 0, bytes, 3, title.length);

        assertEquals("हिंदी खाना", AddRecipeImportHelper.decodeResponseBody(bytes, null));
    }

    @Test
    public void iso88591LabelDecodesAsWindows1252() {
        // HTML-standard behaviour: bytes 0x80-0x9F on an ISO-8859-1-labelled page are the
        // windows-1252 punctuation servers actually send, not C1 controls.
        assertEquals(WINDOWS_1252, AddRecipeImportHelper.charsetForName("ISO-8859-1"));
        assertEquals(WINDOWS_1252, AddRecipeImportHelper.charsetForName("us-ascii"));
        assertNull(AddRecipeImportHelper.charsetForName("not-a-real-charset"));
        assertNull(AddRecipeImportHelper.charsetForName(null));
        assertNull(AddRecipeImportHelper.charsetForName("  "));
    }

    @Test
    public void doubleEncodedUtf8MojibakeIsRepaired() {
        String[] originals = {"café con ñandú", "मराठी जेवण"};
        for (String original : originals) {
            // Simulate a server that decoded UTF-8 as windows-1252 and re-encoded as UTF-8.
            String mojibake = new String(original.getBytes(StandardCharsets.UTF_8), WINDOWS_1252);
            byte[] bytes = mojibake.getBytes(StandardCharsets.UTF_8);

            assertEquals(
                    original,
                    AddRecipeImportHelper.decodeResponseBody(bytes, "text/html; charset=utf-8"));
        }
    }

    @Test
    public void correctlyDecodedTextIsNotAlteredByRepair() {
        String[] originals = {
                "café con ñandú",
                "हिंदी खाना",
                "हिंदी café ¿Cómo?",
                "salsa €5 “picante”"
        };
        for (String original : originals) {
            assertEquals(original, AddRecipeImportHelper.repairMojibake(original));
        }
    }

    @Test
    public void replacementCharactersAreStripped() {
        byte[] bytes = new byte[]{'c', 'a', 'f', (byte) 0xFF, '!'};

        String decoded = AddRecipeImportHelper.decodeResponseBody(
                bytes, "text/html; charset=utf-8");

        assertEquals("caf!", decoded);
        assertFalse(decoded.contains("\uFFFD"));
    }

    @Test
    public void emptyAndNullBodiesDecodeToEmpty() {
        assertEquals("", AddRecipeImportHelper.decodeResponseBody(null, "text/html"));
        assertEquals("", AddRecipeImportHelper.decodeResponseBody(new byte[0], null));
        assertEquals("", AddRecipeImportHelper.repairMojibake(null));
    }
}
