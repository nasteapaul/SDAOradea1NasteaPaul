package ro.vamal.agent.rules;

import ro.vamal.agent.model.Category;
import ro.vamal.agent.model.DocumentType;
import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Severity;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.model.TransportDocument;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Birouri vamale: format cod (ex. RO123456), existență în registru, corelare cu țările din traseu,
 * birou de ieșire pentru export în afara UE, consecvență între documente.
 */
public class CustomsOfficeRule implements Rule {

    /** Codul de referință al biroului vamal: 2 litere țară + 6 caractere alfanumerice. */
    private static final Pattern OFFICE = Pattern.compile("^[A-Z]{2}[A-Z0-9]{6}$");

    @Override
    public String name() {
        return "Birouri vamale";
    }

    @Override
    public List<Finding> check(Shipment s, CheckConfig cfg) {
        List<Finding> out = new ArrayList<>();
        String loading = firstNonBlank(s, true);
        String destination = firstNonBlank(s, false);

        for (TransportDocument d : s.documentsOrEmpty()) {
            checkOffice(d, d.officeOfDeparture(), "plecare", cfg, out);
            checkOffice(d, d.officeOfDestination(), "destinație", cfg, out);
            checkOffice(d, d.officeOfExit(), "ieșire", cfg, out);
            for (String t : d.transitOfficesOrEmpty()) {
                checkOffice(d, t, "tranzit", cfg, out);
            }

            // Biroul de plecare trebuie să fie în țara de încărcare.
            if (validFormat(d.officeOfDeparture()) && loading != null
                    && !country(d.officeOfDeparture()).equals(loading)) {
                out.add(Finding.error(Category.VAMA, "BIROU_PLECARE_TARA",
                        "Biroul vamal de plecare " + Text.code(d.officeOfDeparture()) + " este în " + country(d.officeOfDeparture())
                                + ", dar marfa se încarcă în " + loading + ".", d.ref()));
            }

            if (d.type() == DocumentType.TRANSIT_DECLARATION) {
                checkTransit(d, destination, out);
            }
            if (d.type() == DocumentType.EXPORT_DECLARATION) {
                checkExport(d, destination, out);
            }
        }

        CrossCheck.sameValue(s, out, Category.VAMA, Severity.EROARE, "BIROU_PLECARE_DIFERIT",
                "Biroul vamal de plecare", TransportDocument::officeOfDeparture, Text::code);
        CrossCheck.sameValue(s, out, Category.VAMA, Severity.EROARE, "BIROU_DESTINATIE_DIFERIT",
                "Biroul vamal de destinație", TransportDocument::officeOfDestination, Text::code);
        CrossCheck.sameValue(s, out, Category.VAMA, Severity.EROARE, "BIROU_IESIRE_DIFERIT",
                "Biroul vamal de ieșire", TransportDocument::officeOfExit, Text::code);
        return out;
    }

    private void checkTransit(TransportDocument d, String destination, List<Finding> out) {
        if (validFormat(d.officeOfDestination()) && destination != null
                && !country(d.officeOfDestination()).equals(destination)) {
            out.add(Finding.warning(Category.VAMA, "BIROU_DESTINATIE_TARA",
                    "Biroul vamal de destinație " + Text.code(d.officeOfDestination()) + " este în "
                            + country(d.officeOfDestination()) + ", dar destinația mărfii este " + destination
                            + ". Verificați dacă tranzitul se încheie intenționat în altă țară.", d.ref()));
        }
        if (Text.code(d.officeOfDeparture()) != null
                && Text.code(d.officeOfDeparture()).equals(Text.code(d.officeOfDestination()))) {
            out.add(Finding.error(Category.VAMA, "BIROU_PLECARE_EGAL_DESTINATIE",
                    "Biroul de plecare și cel de destinație sunt identice (" + Text.code(d.officeOfDeparture()) + ").", d.ref()));
        }

        Set<String> seen = new HashSet<>();
        for (String t : d.transitOfficesOrEmpty()) {
            String c = Text.code(t);
            if (!seen.add(c)) {
                out.add(Finding.warning(Category.VAMA, "BIROU_TRANZIT_DUPLICAT",
                        "Biroul de tranzit " + c + " apare de mai multe ori.", d.ref()));
            }
            if (c.equals(Text.code(d.officeOfDeparture())) || c.equals(Text.code(d.officeOfDestination()))) {
                out.add(Finding.warning(Category.VAMA, "BIROU_TRANZIT_REDUNDANT",
                        "Biroul de tranzit " + c + " coincide cu biroul de plecare sau de destinație.", d.ref()));
            }
        }

        // Traseu care iese din UE și reintră (ex. RO -> RS -> HU) cere birouri de tranzit la intrare.
        String depCountry = validFormat(d.officeOfDeparture()) ? country(d.officeOfDeparture()) : null;
        String destCountry = validFormat(d.officeOfDestination()) ? country(d.officeOfDestination()) : null;
        if (depCountry != null && destCountry != null && !depCountry.equals(destCountry)
                && d.transitOfficesOrEmpty().isEmpty()
                && (!Text.EU_COUNTRIES.contains(depCountry) || !Text.EU_COUNTRIES.contains(destCountry))) {
            out.add(Finding.warning(Category.VAMA, "LIPSA_BIROU_TRANZIT",
                    "Tranzit " + depCountry + " → " + destCountry + " care traversează granița vamală a UE, "
                            + "dar nu este declarat niciun birou de tranzit.", d.ref()));
        }
    }

    private void checkExport(TransportDocument d, String destination, List<Finding> out) {
        if (validFormat(d.officeOfDeparture()) && !Text.EU_COUNTRIES.contains(country(d.officeOfDeparture()))) {
            out.add(Finding.error(Category.VAMA, "BIROU_EXPORT_NON_UE",
                    "Biroul de export " + Text.code(d.officeOfDeparture()) + " nu este într-un stat membru UE.", d.ref()));
        }
        boolean leavesEu = destination != null && !Text.EU_COUNTRIES.contains(destination);
        if (leavesEu && Text.isBlank(d.officeOfExit())) {
            out.add(Finding.error(Category.VAMA, "LIPSA_BIROU_IESIRE",
                    "Marfa pleacă în afara UE (" + destination + "), dar declarația de export nu are birou vamal de ieșire.",
                    d.ref()));
        }
        if (validFormat(d.officeOfExit()) && !Text.EU_COUNTRIES.contains(country(d.officeOfExit()))) {
            out.add(Finding.error(Category.VAMA, "BIROU_IESIRE_NON_UE",
                    "Biroul de ieșire " + Text.code(d.officeOfExit()) + " trebuie să fie la frontiera externă a UE, "
                            + "nu într-o țară terță.", d.ref()));
        }
        if (destination != null && Text.EU_COUNTRIES.contains(destination)) {
            out.add(Finding.warning(Category.VAMA, "EXPORT_IN_UE",
                    "Declarație de export, dar destinația (" + destination + ") este în UE — livrare intracomunitară?",
                    d.ref()));
        }
    }

    private void checkOffice(TransportDocument d, String office, String role, CheckConfig cfg, List<Finding> out) {
        if (Text.isBlank(office)) return;
        String c = Text.code(office);
        if (!OFFICE.matcher(c).matches()) {
            out.add(Finding.error(Category.VAMA, "BIROU_FORMAT",
                    "Cod birou vamal de " + role + " invalid: \"" + office
                            + "\" (format: 2 litere țară + 6 caractere, ex. RO123456).", d.ref()));
        } else if (!cfg.officeRegistry().isEmpty() && !cfg.officeRegistry().contains(c)) {
            out.add(Finding.warning(Category.VAMA, "BIROU_NECUNOSCUT",
                    "Biroul vamal de " + role + " " + c + " nu apare în lista de birouri vamale încărcată.", d.ref()));
        }
    }

    private static boolean validFormat(String office) {
        return !Text.isBlank(office) && OFFICE.matcher(Text.code(office)).matches();
    }

    private static String country(String office) {
        return Text.code(office).substring(0, 2);
    }

    private static String firstNonBlank(Shipment s, boolean loading) {
        // CMR-ul are prioritate, apoi celelalte documente.
        return s.documentsOrEmpty().stream()
                .sorted((a, b) -> Boolean.compare(b.type() == DocumentType.CMR, a.type() == DocumentType.CMR))
                .map(d -> loading ? d.countryOfLoading() : d.countryOfDestination())
                .filter(v -> !Text.isBlank(v))
                .map(Text::code)
                .findFirst()
                .orElse(null);
    }
}
