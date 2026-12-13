package ro.vamal.agent.model;

/** Tipurile de documente dintr-un dosar de transport. */
public enum DocumentType {
    CMR("Scrisoare de trăsură CMR"),
    INVOICE("Factură comercială"),
    PACKING_LIST("Listă de colisaj (packing list)"),
    TRANSIT_DECLARATION("Declarație de tranzit (T1/T2 - NCTS)"),
    EXPORT_DECLARATION("Declarație de export (EX/MRN)");

    private final String label;

    DocumentType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
