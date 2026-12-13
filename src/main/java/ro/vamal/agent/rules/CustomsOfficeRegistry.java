package ro.vamal.agent.rules;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Registru de birouri vamale (cod -> denumire).
 *
 * <p>Se încarcă dintr-un fișier, cu formatul recunoscut automat:
 * <ul>
 *   <li><b>XML-ul oficial EU Customs Office List (COL)</b> descărcat de pe portalul Comisiei Europene
 *       (CS/RD2): se citesc {@code ReferenceNumber} și {@code CustomsOfficeUsualName}, atât în forma
 *       {@code <ReferenceNumber>RO000100</ReferenceNumber>}, cât și
 *       {@code <dataItem name="ReferenceNumber">RO000100</dataItem>};</li>
 *   <li><b>CSV</b> (separator {@code ;}, tab sau virgulă), fie simplu {@code cod;denumire}, fie cu un rând de
 *       antet din care se aleg coloanele de cod („Reference Number”, „cod”) și de denumire („Usual Name”, „denumire”).
 *       Liniile care încep cu '#' sunt ignorate.</li>
 * </ul>
 *
 * <p>Implicit se folosește lista oficială inclusă în aplicație ({@code /birouri-vamale-col.csv}, actualizată de
 * workflow-ul {@code birouri-vamale.yml}). Dacă lipsește, registrul e gol și se verifică doar formatul codului.
 */
public final class CustomsOfficeRegistry {

    private static final Pattern CODE = Pattern.compile("^[A-Z]{2}[A-Z0-9]{6}$");
    private static final Pattern XML_REF = Pattern.compile(
            "(?:<(?:[\\w.-]+:)?ReferenceNumber\\s*>|name\\s*=\\s*\"ReferenceNumber\"\\s*>)\\s*([A-Za-z]{2}[A-Za-z0-9]{6})\\s*<");
    private static final Pattern XML_NAME = Pattern.compile(
            "(?:<(?:[\\w.-]+:)?(?:CustomsOffice)?UsualName\\s*>|name\\s*=\\s*\"(?:CustomsOffice)?UsualName\"\\s*>)([^<]*)<");

    private final Map<String, String> offices;

    private CustomsOfficeRegistry(Map<String, String> offices) {
        this.offices = Collections.unmodifiableMap(offices);
    }

    public static CustomsOfficeRegistry empty() {
        return new CustomsOfficeRegistry(Map.of());
    }

    /** Resursa cu lista oficială COL, inclusă în aplicație. */
    public static final String BUNDLED_RESOURCE = "/birouri-vamale-col.csv";

    /** Lista oficială inclusă în aplicație, sau un registru gol dacă nu există. */
    public static CustomsOfficeRegistry bundled() {
        try (var in = CustomsOfficeRegistry.class.getResourceAsStream(BUNDLED_RESOURCE)) {
            return in == null ? empty() : parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return empty();
        }
    }

    /** Încarcă registrul dintr-un fișier XML COL sau CSV (formatul se recunoaște automat). */
    public static CustomsOfficeRegistry load(Path file) throws IOException {
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** Interpretează conținutul unui fișier XML COL sau CSV. */
    public static CustomsOfficeRegistry parse(String text) {
        String t = text.startsWith("\uFEFF") ? text.substring(1) : text;
        return new CustomsOfficeRegistry(t.stripLeading().startsWith("<") ? parseXml(t) : parseCsv(t));
    }

    private static Map<String, String> parseXml(String text) {
        Map<String, String> map = new LinkedHashMap<>();
        Matcher ref = XML_REF.matcher(text);
        Matcher name = XML_NAME.matcher(text);
        if (!ref.find()) return map;
        while (true) {
            String code = ref.group(1).toUpperCase(Locale.ROOT);
            int from = ref.end();
            boolean more = ref.find();
            int to = more ? ref.start() : text.length();
            String n = name.region(from, to).find() ? unescape(name.group(1).strip()) : "";
            map.merge(code, n, (old, nu) -> old.isEmpty() ? nu : old);
            if (!more) return map;
        }
    }

    private static Map<String, String> parseCsv(String text) {
        Map<String, String> map = new LinkedHashMap<>();
        int codeCol = 0, nameCol = -1;
        boolean headerSeen = false;
        for (String raw : text.split("\\R")) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] f = split(line);
            if (!headerSeen && !looksLikeCode(f[0])) {
                headerSeen = true;
                int c = findColumn(f, "refer", "cod", "code");
                if (c >= 0) codeCol = c;
                nameCol = findColumn(f, "usual", "name", "denumire", "nume");
                if (c >= 0 || nameCol >= 0) continue;
            }
            headerSeen = true;
            if (codeCol >= f.length) continue;
            if (!looksLikeCode(f[codeCol])) continue;
            String code = norm(f[codeCol]);
            int nc = nameCol >= 0 ? nameCol : (codeCol + 1);
            String n = nc < f.length ? unquote(f[nc]) : "";
            map.merge(code, n, (old, nu) -> old.isEmpty() ? nu : old);
        }
        return map;
    }

    /** În CSV un cod real are și cifre: un cuvânt de 8 litere (ex. un antet) nu e cod de birou. */
    private static boolean looksLikeCode(String field) {
        String c = norm(field);
        return CODE.matcher(c).matches() && c.chars().anyMatch(Character::isDigit);
    }

    private static String[] split(String line) {
        String sep = line.contains(";") ? ";" : line.contains("\t") ? "\t" : ",";
        return line.split(Pattern.quote(sep), -1);
    }

    private static int findColumn(String[] header, String... keys) {
        for (String k : keys) {
            for (int i = 0; i < header.length; i++) {
                if (unquote(header[i]).toLowerCase(Locale.ROOT).contains(k)) return i;
            }
        }
        return -1;
    }

    private static String unquote(String s) {
        String t = s.strip();
        if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length() - 1).replace("\"\"", "\"");
        return t.strip();
    }

    private static String norm(String s) {
        return unquote(s).toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    private static String unescape(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
    }

    public boolean isEmpty() {
        return offices.isEmpty();
    }

    public int size() {
        return offices.size();
    }

    public boolean contains(String code) {
        return code != null && offices.containsKey(code.strip().toUpperCase(Locale.ROOT));
    }

    public Optional<String> nameOf(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(offices.get(code.strip().toUpperCase(Locale.ROOT)));
    }

    /** Scrie registrul ca CSV compact {@code cod;denumire}, sortat după cod. */
    public void writeCsv(Path out) throws IOException {
        try (Writer w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            w.write("# Registru birouri vamale: cod;denumire (" + offices.size() + " birouri)\n");
            for (String code : offices.keySet().stream().sorted().toList()) {
                w.write(code + ";" + offices.get(code).replace(";", ",").replaceAll("\\R", " ") + "\n");
            }
        }
    }
}
