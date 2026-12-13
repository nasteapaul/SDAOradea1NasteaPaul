package ro.vamal.agent.rules;

import ro.vamal.agent.model.Category;
import ro.vamal.agent.model.DocumentType;
import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Item;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.model.TransportDocument;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Greutăți: netă ≤ brută, suma pozițiilor = totalul, aceeași greutate în toate documentele,
 * încărcătură plauzibilă pentru transport rutier.
 */
public class WeightConsistencyRule implements Rule {

    @Override
    public String name() {
        return "Greutăți";
    }

    @Override
    public List<Finding> check(Shipment s, CheckConfig cfg) {
        List<Finding> out = new ArrayList<>();

        for (TransportDocument d : s.documentsOrEmpty()) {
            checkInternal(d, cfg, out);
        }

        compareAcrossDocuments(s, cfg, out, "brută", WeightConsistencyRule::effectiveGross, "GREUTATE_BRUTA_DIFERITA");
        compareAcrossDocuments(s, cfg, out, "netă", WeightConsistencyRule::effectiveNet, "GREUTATE_NETA_DIFERITA");

        for (TransportDocument d : s.documentsOrEmpty()) {
            Double gross = effectiveGross(d);
            if (gross != null && !Text.isBlank(d.vehiclePlate()) && gross > cfg.maxRoadPayloadKg()) {
                out.add(Finding.warning(Category.GREUTATE, "SUPRAINCARCARE",
                        "Greutatea brută " + Text.kg(gross) + " depășește încărcătura maximă plauzibilă pentru un camion ("
                                + Text.kg(cfg.maxRoadPayloadKg()) + "). Verificați dacă greutatea sau unitatea de măsură e corectă.",
                        d.ref()));
            }
        }
        return out;
    }

    private void checkInternal(TransportDocument d, CheckConfig cfg, List<Finding> out) {
        if (d.totalGrossKg() != null && d.totalGrossKg() <= 0) {
            out.add(Finding.error(Category.GREUTATE, "GREUTATE_INVALIDA",
                    "Greutatea brută totală trebuie să fie pozitivă (" + Text.kg(d.totalGrossKg()) + ").", d.ref()));
        }
        if (d.totalGrossKg() != null && d.totalNetKg() != null && d.totalNetKg() > d.totalGrossKg()) {
            out.add(Finding.error(Category.GREUTATE, "NETA_PESTE_BRUTA",
                    "Greutatea netă (" + Text.kg(d.totalNetKg()) + ") este mai mare decât cea brută ("
                            + Text.kg(d.totalGrossKg()) + ").", d.ref()));
        }

        List<Item> items = d.itemsOrEmpty();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it.grossKg() != null && it.netKg() != null && it.netKg() > it.grossKg()) {
                out.add(Finding.error(Category.GREUTATE, "NETA_PESTE_BRUTA_POZITIE",
                        "Poziția " + (i + 1) + " (" + it.description() + "): netă " + Text.kg(it.netKg())
                                + " > brută " + Text.kg(it.grossKg()) + ".", d.ref()));
            }
        }

        compareSum(d, cfg, out, "brută", d.totalGrossKg(), Item::grossKg, "SUMA_BRUTA_DIFERITA");
        compareSum(d, cfg, out, "netă", d.totalNetKg(), Item::netKg, "SUMA_NETA_DIFERITA");
    }

    private void compareSum(TransportDocument d, CheckConfig cfg, List<Finding> out, String kind,
                            Double total, Function<Item, Double> getter, String code) {
        Double sum = sum(d.itemsOrEmpty(), getter);
        if (total == null || sum == null) return;
        double diff = Math.abs(total - sum);
        if (diff > cfg.toleranceFor(total)) {
            out.add(Finding.error(Category.GREUTATE, code,
                    "Greutatea " + kind + " totală (" + Text.kg(total) + ") nu corespunde cu suma pozițiilor ("
                            + Text.kg(sum) + "), diferență " + Text.kg(diff) + ".", d.ref()));
        }
    }

    private void compareAcrossDocuments(Shipment s, CheckConfig cfg, List<Finding> out, String kind,
                                        Function<TransportDocument, Double> getter, String code) {
        List<TransportDocument> withValue = s.documentsOrEmpty().stream()
                .filter(d -> getter.apply(d) != null)
                .toList();
        if (withValue.size() < 2) return;

        // Referința: CMR-ul pentru greutatea brută (e cântărită la încărcare), altfel primul document.
        TransportDocument ref = withValue.stream()
                .filter(d -> d.type() == DocumentType.CMR && kind.equals("brută"))
                .findFirst()
                .orElse(withValue.get(0));
        double refValue = getter.apply(ref);

        for (TransportDocument d : withValue) {
            if (d == ref) continue;
            double v = getter.apply(d);
            double diff = Math.abs(v - refValue);
            if (diff > cfg.toleranceFor(refValue)) {
                out.add(Finding.error(Category.GREUTATE, code,
                        "Greutatea " + kind + " diferă: " + ref.ref() + " = " + Text.kg(refValue) + ", "
                                + d.ref() + " = " + Text.kg(v) + " (diferență " + Text.kg(diff) + ", "
                                + String.format(java.util.Locale.ROOT, "%.2f%%", diff / refValue * 100) + ").",
                        ref.ref(), d.ref()));
            }
        }
    }

    static Double effectiveGross(TransportDocument d) {
        return d.totalGrossKg() != null ? d.totalGrossKg() : sum(d.itemsOrEmpty(), Item::grossKg);
    }

    static Double effectiveNet(TransportDocument d) {
        return d.totalNetKg() != null ? d.totalNetKg() : sum(d.itemsOrEmpty(), Item::netKg);
    }

    /** Suma valorilor, sau null dacă vreo poziție nu are valoarea completată. */
    private static Double sum(List<Item> items, Function<Item, Double> getter) {
        if (items.isEmpty() || items.stream().map(getter).anyMatch(Objects::isNull)) return null;
        return items.stream().map(getter).mapToDouble(Double::doubleValue).sum();
    }
}
