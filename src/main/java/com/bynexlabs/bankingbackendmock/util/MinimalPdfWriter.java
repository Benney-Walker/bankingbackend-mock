package com.bynexlabs.bankingbackendmock.util;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes a plain text-only PDF (A4, Helvetica) without JasperReports. bankingbackend's statements
 * and reports are real JasperReports layouts; the mock only needs a valid PDF the apps can save,
 * open and share, so it prints the same figures as lines of text.
 */
public final class MinimalPdfWriter {

    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int LEFT_MARGIN = 50;
    private static final int TOP_LINE_Y = 790;
    private static final int TITLE_FONT_SIZE = 14;
    private static final int BODY_FONT_SIZE = 9;
    private static final int LINE_HEIGHT = 13;
    private static final int LINES_PER_PAGE = 54;
    private static final int FIRST_PAGE_OBJECT = 4;
    private static final char UNPRINTABLE = '?';
    private static final int LAST_LATIN1_CHAR = 255;

    private MinimalPdfWriter() {
    }

    public static byte[] write(String title, List<String> lines) {
        List<List<String>> pages = splitIntoPages(lines);
        List<String> objects = new ArrayList<>();
        objects.add("<< /Type /Catalog /Pages 2 0 R >>");
        objects.add(pagesObject(pages.size()));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        for (int index = 0; index < pages.size(); index++) {
            int contentObject = FIRST_PAGE_OBJECT + index * 2 + 1;
            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + PAGE_WIDTH + " " + PAGE_HEIGHT + "]"
                    + " /Resources << /Font << /F1 3 0 R >> >> /Contents " + contentObject + " 0 R >>");
            String stream = contentStream(index == 0 ? title : null, pages.get(index));
            objects.add("<< /Length " + latin1(stream).length + " >>\nstream\n" + stream + "\nendstream");
        }
        return assemble(objects);
    }

    private static List<List<String>> splitIntoPages(List<String> lines) {
        List<List<String>> pages = new ArrayList<>();
        for (int start = 0; start < lines.size(); start += LINES_PER_PAGE) {
            pages.add(lines.subList(start, Math.min(start + LINES_PER_PAGE, lines.size())));
        }
        if (pages.isEmpty()) {
            pages.add(List.of());
        }
        return pages;
    }

    private static String pagesObject(int pageCount) {
        StringBuilder kids = new StringBuilder();
        for (int index = 0; index < pageCount; index++) {
            kids.append(FIRST_PAGE_OBJECT + index * 2).append(" 0 R ");
        }
        return "<< /Type /Pages /Kids [" + kids.toString().trim() + "] /Count " + pageCount + " >>";
    }

    private static String contentStream(String title, List<String> lines) {
        StringBuilder stream = new StringBuilder("BT\n");
        int y = TOP_LINE_Y;
        if (title != null) {
            stream.append("/F1 ").append(TITLE_FONT_SIZE).append(" Tf\n");
            stream.append("1 0 0 1 ").append(LEFT_MARGIN).append(' ').append(y).append(" Tm\n");
            stream.append('(').append(escape(title)).append(") Tj\n");
            y -= LINE_HEIGHT * 2;
        }
        stream.append("/F1 ").append(BODY_FONT_SIZE).append(" Tf\n");
        for (String line : lines) {
            stream.append("1 0 0 1 ").append(LEFT_MARGIN).append(' ').append(y).append(" Tm\n");
            stream.append('(').append(escape(line)).append(") Tj\n");
            y -= LINE_HEIGHT;
        }
        return stream.append("ET").toString();
    }

    // Builds the file and its cross-reference table, which needs each object's byte offset.
    private static byte[] assemble(List<String> objects) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeLatin1(out, "%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (int index = 0; index < objects.size(); index++) {
            offsets.add(out.size());
            writeLatin1(out, (index + 1) + " 0 obj\n" + objects.get(index) + "\nendobj\n");
        }
        int xrefOffset = out.size();
        StringBuilder xref = new StringBuilder("xref\n0 " + (objects.size() + 1) + "\n0000000000 65535 f \n");
        for (int offset : offsets) {
            xref.append(String.format("%010d 00000 n \n", offset));
        }
        xref.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\n");
        xref.append("startxref\n").append(xrefOffset).append("\n%%EOF\n");
        writeLatin1(out, xref.toString());
        return out.toByteArray();
    }

    private static String escape(String text) {
        StringBuilder escaped = new StringBuilder();
        for (char character : text.toCharArray()) {
            if (character == '\\' || character == '(' || character == ')') {
                escaped.append('\\').append(character);
            } else if (character > LAST_LATIN1_CHAR || Character.isISOControl(character)) {
                escaped.append(UNPRINTABLE);
            } else {
                escaped.append(character);
            }
        }
        return escaped.toString();
    }

    private static void writeLatin1(ByteArrayOutputStream out, String text) {
        byte[] bytes = latin1(text);
        out.write(bytes, 0, bytes.length);
    }

    private static byte[] latin1(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }
}
