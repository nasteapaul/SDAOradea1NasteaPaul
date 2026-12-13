package ro.vamal.agent.report;

import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Severity;

/** Raport lizibil în consolă. */
public final class TextReportPrinter {

    private TextReportPrinter() {
    }

    public static String print(Report r) {
        StringBuilder sb = new StringBuilder();
        String line = "=".repeat(78);
        sb.append(line).append('\n');
        sb.append(" RAPORT AGENT VAMAL - dosar ").append(r.shipmentId()).append('\n');
        sb.append(" Documente analizate: ").append(r.documentCount())
                .append(" | Erori: ").append(r.count(Severity.EROARE))
                .append(" | Avertismente: ").append(r.count(Severity.AVERTISMENT))
                .append(" | Info: ").append(r.count(Severity.INFO)).append('\n');
        sb.append(" Verdict: ").append(r.verdict()).append('\n');
        sb.append(line).append('\n');

        int i = 1;
        for (Finding f : r.findings()) {
            String icon = switch (f.severity()) {
                case EROARE -> "[X]";
                case AVERTISMENT -> "[!]";
                case INFO -> "[i]";
            };
            sb.append(String.format("%2d. %s %-11s %-14s %s%n", i++, icon, f.severity(), f.category(), f.code()));
            sb.append("       ").append(f.message()).append('\n');
            if (!f.documents().isEmpty()) {
                sb.append("       Documente: ").append(String.join(", ", f.documents())).append('\n');
            }
        }
        if (r.findings().isEmpty()) {
            sb.append(" Toate verificările au trecut.\n");
        }
        return sb.toString();
    }
}
