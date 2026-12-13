package ro.vamal.agent.rules;

import ro.vamal.agent.model.Category;
import ro.vamal.agent.model.DocumentType;
import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.model.TransportDocument;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Verifică dacă dosarul e complet și dacă fiecare document are câmpurile obligatorii. */
public class RequiredFieldsRule implements Rule {

    private record Field(String label, Predicate<TransportDocument> present) {
    }

    private static Field f(String label, Predicate<TransportDocument> present) {
        return new Field(label, present);
    }

    private static final Field NUMBER = f("număr document", d -> !Text.isBlank(d.number()));
    private static final Field DATE = f("dată", d -> d.date() != null);
    private static final Field CONSIGNOR = f("expeditor", d -> d.consignor() != null && !Text.isBlank(d.consignor().name()));
    private static final Field CONSIGNEE = f("destinatar", d -> d.consignee() != null && !Text.isBlank(d.consignee().name()));
    private static final Field GROSS = f("greutate brută totală", d -> d.totalGrossKg() != null);
    private static final Field NET = f("greutate netă totală", d -> d.totalNetKg() != null);
    private static final Field PACKAGES = f("număr colete", d -> d.totalPackages() != null);
    private static final Field ITEMS = f("poziții marfă", d -> !d.itemsOrEmpty().isEmpty());
    private static final Field VEHICLE = f("număr înmatriculare vehicul", d -> !Text.isBlank(d.vehiclePlate()));
    private static final Field LOAD_COUNTRY = f("țara de încărcare", d -> !Text.isBlank(d.countryOfLoading()));
    private static final Field DEST_COUNTRY = f("țara de destinație", d -> !Text.isBlank(d.countryOfDestination()));

    private static final Map<DocumentType, List<Field>> REQUIRED = new LinkedHashMap<>();

    static {
        REQUIRED.put(DocumentType.CMR, List.of(NUMBER, DATE, CONSIGNOR, CONSIGNEE,
                f("transportator", d -> d.carrier() != null && !Text.isBlank(d.carrier().name())),
                f("locul încărcării", d -> !Text.isBlank(d.placeOfLoading())),
                f("locul livrării", d -> !Text.isBlank(d.placeOfDelivery())),
                VEHICLE, GROSS, PACKAGES));
        REQUIRED.put(DocumentType.INVOICE, List.of(NUMBER, DATE, CONSIGNOR, CONSIGNEE, ITEMS));
        REQUIRED.put(DocumentType.PACKING_LIST, List.of(NUMBER, GROSS, NET, PACKAGES, ITEMS));
        REQUIRED.put(DocumentType.TRANSIT_DECLARATION, List.of(NUMBER, DATE, CONSIGNOR, CONSIGNEE, VEHICLE,
                LOAD_COUNTRY, DEST_COUNTRY, GROSS, PACKAGES, ITEMS,
                f("birou vamal de plecare", d -> !Text.isBlank(d.officeOfDeparture())),
                f("birou vamal de destinație", d -> !Text.isBlank(d.officeOfDestination()))));
        REQUIRED.put(DocumentType.EXPORT_DECLARATION, List.of(NUMBER, DATE, CONSIGNOR, CONSIGNEE,
                LOAD_COUNTRY, DEST_COUNTRY, GROSS, NET, PACKAGES, ITEMS,
                f("birou vamal de export", d -> !Text.isBlank(d.officeOfDeparture()))));
    }

    @Override
    public String name() {
        return "Completitudine";
    }

    @Override
    public List<Finding> check(Shipment s, CheckConfig config) {
        List<Finding> out = new ArrayList<>();

        if (s.documentsOrEmpty().isEmpty()) {
            out.add(Finding.error(Category.COMPLETITUDINE, "DOSAR_GOL", "Dosarul nu conține niciun document."));
            return out;
        }
        if (s.ofType(DocumentType.CMR).isEmpty()) {
            out.add(Finding.error(Category.COMPLETITUDINE, "LIPSA_CMR",
                    "Lipsește scrisoarea de trăsură CMR din dosar."));
        }
        if (s.ofType(DocumentType.INVOICE).isEmpty()) {
            out.add(Finding.error(Category.COMPLETITUDINE, "LIPSA_FACTURA",
                    "Lipsește factura comercială din dosar."));
        }
        if (s.ofType(DocumentType.TRANSIT_DECLARATION).isEmpty()
                && s.ofType(DocumentType.EXPORT_DECLARATION).isEmpty()) {
            out.add(Finding.warning(Category.COMPLETITUDINE, "LIPSA_DECLARATIE",
                    "Nu există nicio declarație vamală (tranzit sau export) în dosar."));
        }

        for (TransportDocument d : s.documentsOrEmpty()) {
            if (d.type() == null) {
                out.add(Finding.error(Category.COMPLETITUDINE, "TIP_NECUNOSCUT",
                        "Document fără tip (nr. " + d.number() + ")."));
                continue;
            }
            List<String> missing = REQUIRED.getOrDefault(d.type(), List.of()).stream()
                    .filter(field -> !field.present().test(d))
                    .map(Field::label)
                    .toList();
            if (!missing.isEmpty()) {
                out.add(Finding.error(Category.COMPLETITUDINE, "CAMPURI_LIPSA",
                        d.type().label() + ": lipsesc câmpurile obligatorii: " + String.join(", ", missing) + ".",
                        d.ref()));
            }
        }
        return out;
    }
}
