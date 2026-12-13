package ro.vamal.agent.rules;

import ro.vamal.agent.model.Category;
import ro.vamal.agent.model.DocumentType;
import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Item;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.model.TransportDocument;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Coduri HS/NC: format valid și aceleași coduri în factură și în declarațiile vamale. */
public class GoodsRule implements Rule {

    private static final Pattern HS = Pattern.compile("^[0-9]{6}([0-9]{2}){0,2}$");

    @Override
    public String name() {
        return "Marfă / coduri HS";
    }

    @Override
    public List<Finding> check(Shipment s, CheckConfig cfg) {
        List<Finding> out = new ArrayList<>();
        for (TransportDocument d : s.documentsOrEmpty()) {
            for (Item it : d.itemsOrEmpty()) {
                if (Text.isBlank(it.hsCode())) {
                    if (isDeclaration(d)) {
                        out.add(Finding.error(Category.MARFA, "HS_LIPSA",
                                "Poziția \"" + it.description() + "\" nu are cod HS/NC.", d.ref()));
                    }
                } else if (!HS.matcher(hs(it.hsCode())).matches()) {
                    out.add(Finding.error(Category.MARFA, "HS_FORMAT",
                            "Cod HS/NC invalid \"" + it.hsCode() + "\" la poziția \"" + it.description()
                                    + "\" (6, 8 sau 10 cifre).", d.ref()));
                }
            }
        }

        // Comparăm la nivel de subpoziție (primele 6 cifre), comune la nivel mondial.
        for (TransportDocument invoice : s.ofType(DocumentType.INVOICE)) {
            Set<String> inv = hs6(invoice);
            if (inv.isEmpty()) continue;
            for (TransportDocument decl : s.documentsOrEmpty()) {
                if (!isDeclaration(decl)) continue;
                Set<String> dec = hs6(decl);
                if (dec.isEmpty()) continue;
                if (!inv.equals(dec)) {
                    Set<String> onlyInv = new TreeSet<>(inv);
                    onlyInv.removeAll(dec);
                    Set<String> onlyDec = new TreeSet<>(dec);
                    onlyDec.removeAll(inv);
                    out.add(Finding.error(Category.MARFA, "HS_DIFERIT",
                            "Codurile HS diferă între factură și declarație. Doar în factură: " + onlyInv
                                    + "; doar în declarație: " + onlyDec + ".", invoice.ref(), decl.ref()));
                }
            }
        }
        return out;
    }

    private static boolean isDeclaration(TransportDocument d) {
        return d.type() == DocumentType.TRANSIT_DECLARATION || d.type() == DocumentType.EXPORT_DECLARATION;
    }

    private static String hs(String code) {
        return code.replaceAll("[\\s.]", "");
    }

    private static Set<String> hs6(TransportDocument d) {
        Set<String> set = new TreeSet<>();
        for (Item it : d.itemsOrEmpty()) {
            if (Text.isBlank(it.hsCode())) continue;
            String c = hs(it.hsCode());
            if (HS.matcher(c).matches()) set.add(c.substring(0, 6));
        }
        return set;
    }
}
