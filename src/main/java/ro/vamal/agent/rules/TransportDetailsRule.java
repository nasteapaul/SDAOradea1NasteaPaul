package ro.vamal.agent.rules;

import ro.vamal.agent.model.Category;
import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Severity;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.model.TransportDocument;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Detalii de transport: vehicul, remorcă, containere, țări și locuri de încărcare/livrare. */
public class TransportDetailsRule implements Rule {

    private static final Pattern PLATE = Pattern.compile("^(?=.*[A-Z])(?=.*[0-9])[A-Z0-9]{4,10}$");
    private static final Pattern CONTAINER = Pattern.compile("^[A-Z]{3}[UJZ][0-9]{7}$");
    private static final Pattern COUNTRY = Pattern.compile("^[A-Z]{2}$");

    @Override
    public String name() {
        return "Detalii transport";
    }

    @Override
    public List<Finding> check(Shipment s, CheckConfig cfg) {
        List<Finding> out = new ArrayList<>();

        for (TransportDocument d : s.documentsOrEmpty()) {
            checkPlate(d, d.vehiclePlate(), "vehicul", out);
            checkPlate(d, d.trailerPlate(), "remorcă", out);
            for (String c : d.containersOrEmpty()) {
                String n = Text.plate(c);
                if (!CONTAINER.matcher(n).matches()) {
                    out.add(Finding.error(Category.TRANSPORT, "CONTAINER_FORMAT",
                            "Număr container invalid \"" + c + "\" (format ISO 6346: 4 litere + 7 cifre).", d.ref()));
                } else if (!iso6346CheckDigitOk(n)) {
                    out.add(Finding.error(Category.TRANSPORT, "CONTAINER_CIFRA_CONTROL",
                            "Cifra de control a containerului \"" + c + "\" este greșită (posibilă greșeală de transcriere).",
                            d.ref()));
                }
            }
            checkCountry(d, d.countryOfLoading(), "țara de încărcare", out);
            checkCountry(d, d.countryOfDestination(), "țara de destinație", out);
            if (!Text.isBlank(d.countryOfLoading()) && !Text.isBlank(d.vehiclePlate())
                    && Text.code(d.countryOfLoading()).equals(Text.code(d.countryOfDestination()))) {
                out.add(Finding.warning(Category.TRANSPORT, "TRANSPORT_INTERN",
                        "Țara de încărcare și cea de destinație sunt identice (" + d.countryOfLoading()
                                + ") — e chiar un transport internațional?", d.ref()));
            }
        }

        CrossCheck.sameValue(s, out, Category.TRANSPORT, Severity.EROARE, "VEHICUL_DIFERIT",
                "Numărul de înmatriculare al vehiculului", TransportDocument::vehiclePlate, Text::plate);
        CrossCheck.sameValue(s, out, Category.TRANSPORT, Severity.EROARE, "REMORCA_DIFERITA",
                "Numărul remorcii", TransportDocument::trailerPlate, Text::plate);
        CrossCheck.sameValue(s, out, Category.TRANSPORT, Severity.EROARE, "TARA_INCARCARE_DIFERITA",
                "Țara de încărcare", TransportDocument::countryOfLoading, Text::code);
        CrossCheck.sameValue(s, out, Category.TRANSPORT, Severity.EROARE, "TARA_DESTINATIE_DIFERITA",
                "Țara de destinație", TransportDocument::countryOfDestination, Text::code);
        CrossCheck.sameValue(s, out, Category.TRANSPORT, Severity.AVERTISMENT, "LOC_INCARCARE_DIFERIT",
                "Locul încărcării", TransportDocument::placeOfLoading, Text::company);
        CrossCheck.sameValue(s, out, Category.TRANSPORT, Severity.AVERTISMENT, "LOC_LIVRARE_DIFERIT",
                "Locul livrării", TransportDocument::placeOfDelivery, Text::company);

        // Containerele trebuie să fie aceleași în toate documentele care le menționează.
        List<TransportDocument> withContainers = s.documentsOrEmpty().stream()
                .filter(d -> !d.containersOrEmpty().isEmpty()).toList();
        if (withContainers.size() >= 2) {
            Set<String> ref = normalized(withContainers.get(0));
            for (TransportDocument d : withContainers.subList(1, withContainers.size())) {
                if (!normalized(d).equals(ref)) {
                    out.add(Finding.error(Category.TRANSPORT, "CONTAINERE_DIFERITE",
                            "Containere diferite: " + withContainers.get(0).ref() + " = " + ref + ", "
                                    + d.ref() + " = " + normalized(d) + ".",
                            withContainers.get(0).ref(), d.ref()));
                }
            }
        }
        return out;
    }

    private static Set<String> normalized(TransportDocument d) {
        Set<String> set = new TreeSet<>();
        d.containersOrEmpty().forEach(c -> set.add(Text.plate(c)));
        return set;
    }

    private void checkPlate(TransportDocument d, String plate, String what, List<Finding> out) {
        if (Text.isBlank(plate)) return;
        if (!PLATE.matcher(Text.plate(plate)).matches()) {
            out.add(Finding.warning(Category.TRANSPORT, "INMATRICULARE_FORMAT",
                    "Număr de înmatriculare " + what + " suspect: \"" + plate + "\".", d.ref()));
        }
    }

    private void checkCountry(TransportDocument d, String country, String what, List<Finding> out) {
        if (Text.isBlank(country)) return;
        if (!COUNTRY.matcher(Text.code(country)).matches()) {
            out.add(Finding.error(Category.TRANSPORT, "COD_TARA_INVALID",
                    "Cod de țară invalid pentru " + what + ": \"" + country + "\" (se așteaptă cod ISO din 2 litere, ex. RO).",
                    d.ref()));
        }
    }

    /** Verifică cifra de control ISO 6346 pentru un număr de container normalizat (11 caractere). */
    static boolean iso6346CheckDigitOk(String c) {
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            char ch = c.charAt(i);
            int v = Character.isDigit(ch) ? ch - '0' : isoLetterValue(ch);
            sum += v << i;
        }
        int check = sum % 11 % 10;
        return check == c.charAt(10) - '0';
    }

    private static int isoLetterValue(char ch) {
        // A=10, B=12 ... (se sar 11, 22, 33)
        int v = 10;
        for (char x = 'A'; x < ch; x++) {
            v++;
            if (v % 11 == 0) v++;
        }
        return v;
    }
}
