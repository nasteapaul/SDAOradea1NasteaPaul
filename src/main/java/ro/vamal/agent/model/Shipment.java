package ro.vamal.agent.model;

import java.util.List;
import java.util.Optional;

/** Dosarul unui transport: setul de documente care trebuie să concorde. */
public record Shipment(String id, List<TransportDocument> documents) {

    public List<TransportDocument> documentsOrEmpty() {
        return documents == null ? List.of() : documents;
    }

    public List<TransportDocument> ofType(DocumentType type) {
        return documentsOrEmpty().stream().filter(d -> d.type() == type).toList();
    }

    public Optional<TransportDocument> first(DocumentType type) {
        return ofType(type).stream().findFirst();
    }
}
