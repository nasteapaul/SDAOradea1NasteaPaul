package ro.vamal.agent.rules;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Utilitare de normalizare pentru comparații tolerante. */
final class Text {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Set<String> LEGAL_FORMS = Set.of(
            "srl", "sa", "sca", "snc", "pfa", "ii", "gmbh", "ag", "kg", "ltd", "llc", "inc",
            "kft", "zrt", "bt", "doo", "sro", "spzoo", "sp", "zoo", "bv", "nv", "sas", "sarl", "spa", "co");

    static final Set<String> EU_COUNTRIES = Set.of(
            "AT", "BE", "BG", "CY", "CZ", "DE", "DK", "EE", "ES", "FI", "FR", "GR", "HR", "HU",
            "IE", "IT", "LT", "LU", "LV", "MT", "NL", "PL", "PT", "RO", "SE", "SI", "SK");

    private Text() {
    }

    static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** "bh 12 abc" / "BH-12-ABC" -> "BH12ABC" */
    static String plate(String s) {
        return s == null ? null : s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    static String code(String s) {
        return s == null ? null : s.strip().toUpperCase(Locale.ROOT).replaceAll("\\s", "");
    }

    /** Denumire firmă fără diacritice, punctuație și formă juridică. */
    static String company(String s) {
        if (s == null) return null;
        String n = DIACRITICS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        n = n.toLowerCase(Locale.ROOT).replace(".", "").replaceAll("[^a-z0-9 ]", " ");
        StringBuilder sb = new StringBuilder();
        for (String w : n.split("\\s+")) {
            if (w.isEmpty() || LEGAL_FORMS.contains(w)) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(w);
        }
        return sb.toString();
    }

    /** Similaritate 0..1 pe baza distanței Levenshtein. */
    static double similarity(String a, String b) {
        if (a == null || b == null) return 0;
        if (a.equals(b)) return 1;
        int max = Math.max(a.length(), b.length());
        return max == 0 ? 1 : 1.0 - (double) levenshtein(a, b) / max;
    }

    private static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    static String kg(double v) {
        return String.format(Locale.ROOT, "%,.2f kg", v);
    }
}
