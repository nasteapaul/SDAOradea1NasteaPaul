package ro.vamal.agent.model;

import java.util.List;

/** O neconcordanță găsită de agent. */
public record Finding(
        Severity severity,
        Category category,
        String code,
        String message,
        List<String> documents) {

    public static Finding error(Category c, String code, String msg, String... docs) {
        return new Finding(Severity.EROARE, c, code, msg, List.of(docs));
    }

    public static Finding warning(Category c, String code, String msg, String... docs) {
        return new Finding(Severity.AVERTISMENT, c, code, msg, List.of(docs));
    }

    public static Finding info(Category c, String code, String msg, String... docs) {
        return new Finding(Severity.INFO, c, code, msg, List.of(docs));
    }
}
