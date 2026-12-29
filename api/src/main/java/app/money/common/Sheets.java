package app.money.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.dhatim.fastexcel.reader.Cell;
import org.dhatim.fastexcel.reader.CellType;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.ReadingOptions;
import org.dhatim.fastexcel.reader.Row;

/** Reads and writes CSV and Excel as plain rows of text. Knows nothing about money. */
public final class Sheets {
    public static final int MAX_ROWS = 5000;

    private Sheets() {}

    public static boolean isExcel(byte[] file) {
        return file.length > 3 && file[0] == 'P' && file[1] == 'K';
    }

    /** Old .xls, a file with a password, or a PDF. */
    public static boolean isOther(byte[] file) {
        return file.length > 3 && ((file[0] & 0xFF) == 0xD0 && (file[1] & 0xFF) == 0xCF || file[0] == '%' && file[1] == 'P' && file[2] == 'D');
    }

    public static String text(byte[] file) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            return new String(file, Charset.forName("windows-1252"));
        }
    }

    public static List<List<String>> excel(byte[] file) {
        try (ReadableWorkbook book = new ReadableWorkbook(new ByteArrayInputStream(file), new ReadingOptions(true, false)); Stream<Row> rows = book.getFirstSheet().openStream()) {
            List<List<String>> out = rows.limit(MAX_ROWS + 1L).map(r -> r.stream().map(Sheets::cell).toList()).toList();
            return checked(out);
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException known) throw known;
            throw ApiException.bad("UNREADABLE", "I could not open this Excel file. Save it again as .xlsx or CSV and try once more.");
        }
    }

    private static String cell(Cell cell) {
        if (cell == null || cell.getRawValue() == null) return "";
        if (cell.getType() == CellType.NUMBER) {
            String format = cell.getDataFormatString();
            if (format != null && format.toLowerCase(java.util.Locale.ENGLISH).replaceAll("\\[[^]]*]|\"[^\"]*\"", "").matches(".*[dy].*")) {
                return cell.asDate().toString();
            }
            // 250.1 is often stored as 250.09999999999999
            return new BigDecimal(cell.getRawValue()).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }
        String text = cell.getText();
        return text == null ? "" : text.strip();
    }

    /** Commas, semicolons or tabs. Quotes may hold commas, quotes and new lines. */
    public static List<List<String>> csv(String text) {
        String first = text.lines().filter(l -> !l.isBlank()).findFirst().orElse("");
        char gap = first.indexOf('\t') >= 0 ? '\t' : first.chars().filter(c -> c == ';').count() > first.chars().filter(c -> c == ',').count() ? ';' : ',';
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c != '"') cell.append(c);
                else if (i + 1 < text.length() && text.charAt(i + 1) == '"') cell.append(text.charAt(++i));
                else quoted = false;
            } else if (c == '"' && cell.toString().isBlank()) {
                cell.setLength(0);
                quoted = true;
            } else if (c == gap) {
                row.add(plain(cell));
            } else if (c == '\n' || c == '\r') {
                row.add(plain(cell));
                if (row.stream().anyMatch(s -> !s.isEmpty())) rows.add(row);
                if (rows.size() > MAX_ROWS) break;
                row = new ArrayList<>();
            } else {
                cell.append(c);
            }
        }
        row.add(plain(cell));
        if (row.stream().anyMatch(s -> !s.isEmpty())) rows.add(row);
        return checked(rows);
    }

    private static List<List<String>> checked(List<List<String>> rows) {
        if (rows.size() > MAX_ROWS) throw ApiException.bad("TOO_LARGE", "This file has more than 5,000 rows. Split it into two files.");
        return rows;
    }

    private static String plain(StringBuilder cell) {
        String text = cell.toString().strip();
        cell.setLength(0);
        return text.length() > 1 && text.charAt(0) == '\'' && isRisky(text.charAt(1)) ? text.substring(1) : text;
    }

    /** A sheet program would run such a cell as a formula. */
    private static boolean isRisky(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\'';
    }

    public static byte[] toCsv(List<List<Object>> rows) {
        StringBuilder out = new StringBuilder("\uFEFF"); // so Excel reads ₹ and Tamil correctly
        for (List<Object> row : rows) {
            for (int i = 0; i < row.size(); i++) {
                String text = row.get(i) == null ? "" : row.get(i).toString();
                if (row.get(i) instanceof String && !text.isEmpty() && isRisky(text.charAt(0))) text = "'" + text;
                if (text.matches("(?s).*[\",;\t\r\n].*")) text = "\"" + text.replace("\"", "\"\"") + "\"";
                out.append(i == 0 ? "" : ",").append(text);
            }
            out.append("\r\n");
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] toExcel(String name, List<List<Object>> rows) {
        var out = new ByteArrayOutputStream();
        try (Workbook book = new Workbook(out, "Money", "1.0")) {
            Worksheet sheet = book.newWorksheet(name);
            for (int r = 0; r < rows.size(); r++) {
                for (int c = 0; c < rows.get(r).size(); c++) {
                    switch (rows.get(r).get(c)) {
                        case null -> { }
                        case BigDecimal amount -> {
                            sheet.value(r, c, amount);
                            sheet.style(r, c).format("#,##0.00").set();
                        }
                        case LocalDate day -> {
                            sheet.value(r, c, day);
                            sheet.style(r, c).format("yyyy-mm-dd").set();
                        }
                        case Integer count -> sheet.value(r, c, count);
                        case Object other -> sheet.value(r, c, other.toString());
                    }
                }
            }
            if (!rows.isEmpty()) sheet.range(0, 0, 0, rows.getFirst().size() - 1).style().bold().set();
            sheet.freezePane(0, 1);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
