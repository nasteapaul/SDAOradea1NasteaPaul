package ro.vamal.agent.rules;

import ro.vamal.agent.model.Category;
import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Party;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.model.TransportDocument;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Expeditorul și destinatarul trebuie să fie aceiași în toate documentele; EORI/CUI valid ca format. */
public class PartiesRule implements Rule {

    private static final Pattern EORI = Pattern.compile("^[A-Z]{2}[A-Z0-9]{1,15}$");
    /** Sub acest prag considerăm denumirile firme diferite; între prag și 1 doar le semnalăm. */
    private static final double SAME_THRESHOLD = 0.85;

    @Override
    public String name() {
        return "Parteneri";
    }

    @Override
    public List<Finding> check(Shipment s, CheckConfig cfg) {
        List<Finding> out = new ArrayList<>();
        compare(s, out, "expeditor", TransportDocument::consignor, "EXPEDITOR");
        compare(s, out, "destinatar", TransportDocument::consignee, "DESTINATAR");

        for (TransportDocument d : s.documentsOrEmpty()) {
            for (Party p : new Party[]{d.consignor(), d.consignee()}) {
                if (p == null || Text.isBlank(p.vatOrEori())) continue;
                String id = Text.code(p.vatOrEori());
                if (!EORI.matcher(id).matches()) {
                    out.add(Finding.warning(Category.PARTENERI, "EORI_FORMAT",
                            "Cod EORI/TVA cu format suspect pentru \"" + p.name() + "\": \"" + p.vatOrEori() + "\".", d.ref()));
                } else if (!Text.isBlank(p.country()) && !id.startsWith(Text.code(p.country()))
                        && !(id.startsWith("EL") && Text.code(p.country()).equals("GR"))) {
                    out.add(Finding.warning(Category.PARTENERI, "EORI_TARA",
                            "Codul EORI/TVA " + id + " nu începe cu țara partenerului (" + p.country() + ").", d.ref()));
                }
            }
        }
        return out;
    }

    private void compare(Shipment s, List<Finding> out, String role,
                         Function<TransportDocument, Party> getter, String codePrefix) {
        TransportDocument ref = null;
        for (TransportDocument d : s.documentsOrEmpty()) {
            Party p = getter.apply(d);
            if (p == null || Text.isBlank(p.name())) continue;
            if (ref == null) {
                ref = d;
                continue;
            }
            Party rp = getter.apply(ref);
            double sim = Text.similarity(Text.company(rp.name()), Text.company(p.name()));
            if (sim < SAME_THRESHOLD) {
                out.add(Finding.error(Category.PARTENERI, codePrefix + "_DIFERIT",
                        "Nume diferit pentru " + role + ": \"" + rp.name() + "\" (" + ref.ref() + ") vs \""
                                + p.name() + "\" (" + d.ref() + ").", ref.ref(), d.ref()));
            } else if (sim < 1.0) {
                out.add(Finding.warning(Category.PARTENERI, codePrefix + "_SIMILAR",
                        "Nume ușor diferit pentru " + role + " (posibilă greșeală de scriere): \"" + rp.name()
                                + "\" vs \"" + p.name() + "\".", ref.ref(), d.ref()));
            }
            if (!Text.isBlank(rp.vatOrEori()) && !Text.isBlank(p.vatOrEori())
                    && !Text.code(rp.vatOrEori()).equals(Text.code(p.vatOrEori()))) {
                out.add(Finding.error(Category.PARTENERI, codePrefix + "_EORI_DIFERIT",
                        "Cod EORI/TVA diferit pentru " + role + ": " + rp.vatOrEori() + " (" + ref.ref() + ") vs "
                                + p.vatOrEori() + " (" + d.ref() + ").", ref.ref(), d.ref()));
            }
        }
    }
}
