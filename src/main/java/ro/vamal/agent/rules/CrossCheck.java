package ro.vamal.agent.rules;

import ro.vamal.agent.model.Category;
import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Severity;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.model.TransportDocument;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/** Verifică dacă un câmp are aceeași valoare (normalizată) în toate documentele care îl conțin. */
final class CrossCheck {

    private CrossCheck() {
    }

    static void sameValue(Shipment s, List<Finding> out, Category category, Severity severity, String code,
                          String label, Function<TransportDocument, String> getter, UnaryOperator<String> normalize) {
        Map<String, List<TransportDocument>> byValue = new LinkedHashMap<>();
        for (TransportDocument d : s.documentsOrEmpty()) {
            String raw = getter.apply(d);
            if (Text.isBlank(raw)) continue;
            byValue.computeIfAbsent(normalize.apply(raw), k -> new java.util.ArrayList<>()).add(d);
        }
        if (byValue.size() <= 1) return;

        String detail = byValue.entrySet().stream()
                .map(e -> "\"" + getter.apply(e.getValue().get(0)) + "\" în "
                        + e.getValue().stream().map(TransportDocument::ref).collect(Collectors.joining(", ")))
                .collect(Collectors.joining("; "));
        String[] docs = byValue.values().stream().flatMap(List::stream).map(TransportDocument::ref).toArray(String[]::new);
        out.add(new Finding(severity, category, code, label + " diferă între documente: " + detail + ".", List.of(docs)));
    }
}
