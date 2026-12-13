package ro.vamal.agent.report;

import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Severity;

import java.util.List;

public record Report(String shipmentId, int documentCount, List<Finding> findings) {

    public long count(Severity severity) {
        return findings.stream().filter(f -> f.severity() == severity).count();
    }

    public boolean hasErrors() {
        return count(Severity.EROARE) > 0;
    }

    public String verdict() {
        if (hasErrors()) return "RESPINS - documentele trebuie corectate";
        if (count(Severity.AVERTISMENT) > 0) return "DE VERIFICAT - există avertismente";
        return "OK - nu s-au găsit neconcordanțe";
    }

    public boolean hasCode(String code) {
        return findings.stream().anyMatch(f -> f.code().equals(code));
    }
}
