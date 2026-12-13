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

/** Numărul de colete trebuie să fie același în toate documentele și egal cu suma pozițiilor. */
public class PackageCountRule implements Rule {

    @Override
    public String name() {
        return "Colete";
    }

    @Override
    public List<Finding> check(Shipment s, CheckConfig cfg) {
        List<Finding> out = new ArrayList<>();

        for (TransportDocument d : s.documentsOrEmpty()) {
            Integer sum = sum(d.itemsOrEmpty());
            if (d.totalPackages() != null && sum != null && !d.totalPackages().equals(sum)) {
                out.add(Finding.error(Category.COLETE, "SUMA_COLETE_DIFERITA",
                        "Total colete " + d.totalPackages() + " ≠ suma pozițiilor " + sum + ".", d.ref()));
            }
        }

        List<TransportDocument> withValue = s.documentsOrEmpty().stream()
                .filter(d -> effective(d) != null).toList();
        if (withValue.size() < 2) return out;
        TransportDocument ref = withValue.stream().filter(d -> d.type() == DocumentType.CMR)
                .findFirst().orElse(withValue.get(0));
        int refValue = effective(ref);
        for (TransportDocument d : withValue) {
            if (d != ref && effective(d) != refValue) {
                out.add(Finding.error(Category.COLETE, "COLETE_DIFERITE",
                        "Număr de colete diferit: " + ref.ref() + " = " + refValue + ", "
                                + d.ref() + " = " + effective(d) + ".", ref.ref(), d.ref()));
            }
        }
        return out;
    }

    private static Integer effective(TransportDocument d) {
        return d.totalPackages() != null ? d.totalPackages() : sum(d.itemsOrEmpty());
    }

    private static Integer sum(List<Item> items) {
        if (items.isEmpty() || items.stream().map(Item::packages).anyMatch(Objects::isNull)) return null;
        return items.stream().mapToInt(Item::packages).sum();
    }
}
