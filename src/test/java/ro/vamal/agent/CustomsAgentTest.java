package ro.vamal.agent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ro.vamal.agent.model.DocumentType;
import ro.vamal.agent.model.Item;
import ro.vamal.agent.model.Party;
import ro.vamal.agent.model.Severity;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.model.TransportDocument;
import ro.vamal.agent.report.Report;
import ro.vamal.agent.rules.CheckConfig;
import ro.vamal.agent.rules.CustomsOfficeRegistry;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomsAgentTest {

    private CustomsAgent agent;

    @BeforeEach
    void setUp() {
        // regulile se testează fără lista oficială, ca rezultatele să nu depindă de actualizarea ei
        agent = new CustomsAgent(new CheckConfig(0.5, 1, 24_000, CustomsOfficeRegistry.empty()));
    }

    // ---------- exemplele din /examples ----------

    @Test
    void dosarulCorectNuAreConstatari() throws Exception {
        Report r = agent.check(ShipmentLoader.load(Path.of("examples/dosar-corect.json")));
        assertTrue(r.findings().isEmpty(), () -> "Constatări neașteptate: " + r.findings());
    }

    @Test
    void dosarulCuEroriEsteRespins() throws Exception {
        Report r = agent.check(ShipmentLoader.load(Path.of("examples/dosar-cu-erori.json")));
        assertTrue(r.hasErrors());
        for (String code : List.of("CAMPURI_LIPSA", "NETA_PESTE_BRUTA_POZITIE", "GREUTATE_BRUTA_DIFERITA",
                "COLETE_DIFERITE", "CONTAINER_CIFRA_CONTROL", "VEHICUL_DIFERIT", "BIROU_FORMAT",
                "LIPSA_BIROU_IESIRE", "HS_DIFERIT", "DESTINATAR_SIMILAR")) {
            assertTrue(r.hasCode(code), "lipsește constatarea " + code);
        }
    }

    // ---------- greutăți ----------

    @Test
    void diferentaMicaDeGreutateEsteInToleranta() {
        Report r = check(withDoc(DocumentType.PACKING_LIST, d -> copy(d, 5520.0, d.totalNetKg())));
        // 20 kg din 5500 = 0,36% < 0,5%, dar suma pozițiilor e tot 5500 -> doar în toleranță
        assertFalse(r.hasCode("GREUTATE_BRUTA_DIFERITA"));
    }

    @Test
    void diferentaMareDeGreutateEsteEroare() {
        Report r = check(withDoc(DocumentType.INVOICE, d -> copy(d, 6000.0, d.totalNetKg())));
        assertTrue(r.hasCode("GREUTATE_BRUTA_DIFERITA"));
        assertTrue(r.hasCode("SUMA_BRUTA_DIFERITA"));
    }

    @Test
    void netaMaiMareDecatBrutaEsteEroare() {
        Report r = check(withDoc(DocumentType.PACKING_LIST, d -> copy(d, 5500.0, 5600.0)));
        assertTrue(r.hasCode("NETA_PESTE_BRUTA"));
    }

    @Test
    void incarcaturaNeplauzibilaEsteAvertisment() {
        Shipment s = base();
        List<TransportDocument> docs = new ArrayList<>();
        for (TransportDocument d : s.documents()) {
            List<Item> heavy = d.items().stream()
                    .map(i -> new Item(i.description(), i.hsCode(), i.packages(), i.grossKg() * 10, i.netKg() * 10)).toList();
            docs.add(new TransportDocument(d.type(), d.number(), d.date(), d.consignor(), d.consignee(), d.carrier(),
                    d.vehiclePlate(), d.trailerPlate(), d.containerNumbers(), d.countryOfLoading(),
                    d.countryOfDestination(), d.placeOfLoading(), d.placeOfDelivery(), d.officeOfDeparture(),
                    d.officeOfDestination(), d.officesOfTransit(), d.officeOfExit(), d.totalPackages(),
                    d.totalGrossKg() * 10, d.totalNetKg() == null ? null : d.totalNetKg() * 10, heavy));
        }
        Report r = agent.check(new Shipment("T", docs));
        assertTrue(r.hasCode("SUPRAINCARCARE"));
        assertFalse(r.hasErrors());
    }

    // ---------- transport ----------

    @Test
    void numarDeInmatriculareNormalizat() {
        // "BH-12-ABC" și "bh 12 abc" sunt același vehicul
        Report r = check(withDoc(DocumentType.EXPORT_DECLARATION, d -> plate(d, "bh 12 abc")));
        assertFalse(r.hasCode("VEHICUL_DIFERIT"));
    }

    @Test
    void numarDeInmatriculareDiferit() {
        Report r = check(withDoc(DocumentType.EXPORT_DECLARATION, d -> plate(d, "BH 99 ABC")));
        assertTrue(r.hasCode("VEHICUL_DIFERIT"));
    }

    // ---------- vamă ----------

    @Test
    void biroulDePlecareTrebuieSaFieInTaraDeIncarcare() {
        Report r = check(withDoc(DocumentType.EXPORT_DECLARATION, d -> offices(d, "HU000001", "RO000005", null, null)));
        assertTrue(r.hasCode("BIROU_PLECARE_TARA"));
    }

    @Test
    void biroulDeIesireNuPoateFiInAfaraUE() {
        Report r = check(withDoc(DocumentType.EXPORT_DECLARATION, d -> offices(d, "RO000001", "RS000001", null, null)));
        assertTrue(r.hasCode("BIROU_IESIRE_NON_UE"));
    }

    @Test
    void biroulNecunoscutInRegistruEsteAvertisment() {
        CustomsAgent withRegistry = new CustomsAgent(new CheckConfig(0.5, 1, 24_000, exampleRegistry()));
        Report r = withRegistry.check(withDoc(DocumentType.EXPORT_DECLARATION, d -> offices(d, "RO999999", "RO000005", null, null)));
        assertTrue(r.hasCode("BIROU_NECUNOSCUT"));
        assertEquals(Severity.AVERTISMENT, r.findings().stream()
                .filter(f -> f.code().equals("BIROU_NECUNOSCUT")).findFirst().orElseThrow().severity());
    }

    @Test
    void faraRegistruNuSeVerificaExistentaBiroului() {
        CustomsAgent noRegistry = new CustomsAgent(new CheckConfig(0.5, 1, 24_000, CustomsOfficeRegistry.empty()));
        Report r = noRegistry.check(withDoc(DocumentType.EXPORT_DECLARATION,
                d -> offices(d, "RO999999", "RO000005", null, null)));
        assertFalse(r.hasCode("BIROU_NECUNOSCUT"));
    }

    @Test
    void tranzitFaraBirouriDeTranzitPrinAfaraUE() {
        TransportDocument t1 = new TransportDocument(DocumentType.TRANSIT_DECLARATION, "26ROT1", LocalDate.of(2026, 12, 10),
                consignor(), consignee(), null, "BH12ABC", null, null, "RO", "RS", null, null,
                "RO000001", "RS000002", List.of(), null, 30, 5500.0, 5050.0, items());
        Shipment s = new Shipment("T", List.of(base().documents().get(0), base().documents().get(1), t1));
        Report r = agent.check(s);
        assertTrue(r.hasCode("LIPSA_BIROU_TRANZIT"));
    }

    // ---------- parteneri ----------

    @Test
    void formaJuridicaSiDiacriticeleSuntIgnorate() {
        Report r = check(withDoc(DocumentType.INVOICE, d -> consignorName(d, "BIHOR AUTO PARTS S.R.L.")));
        assertFalse(r.hasCode("EXPEDITOR_DIFERIT"));
        assertFalse(r.hasCode("EXPEDITOR_SIMILAR"));
    }

    @Test
    void expeditorCompletDiferit() {
        Report r = check(withDoc(DocumentType.INVOICE, d -> consignorName(d, "Alt Exportator SA")));
        assertTrue(r.hasCode("EXPEDITOR_DIFERIT"));
    }

    // ---------- completitudine ----------

    @Test
    void lipsaCMR() {
        Shipment s = base();
        Report r = agent.check(new Shipment("T", s.documents().subList(1, s.documents().size())));
        assertTrue(r.hasCode("LIPSA_CMR"));
    }

    // ================= utilitare =================

    private static CustomsOfficeRegistry exampleRegistry() {
        try {
            return CustomsOfficeRegistry.load(Path.of("examples/birouri-exemplu.csv"));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void implicitSeFolosesteListaOficialaInclusa() {
        assertEquals(CustomsOfficeRegistry.bundled().size(), CheckConfig.defaults().officeRegistry().size());
    }

    private Report check(Shipment s) {
        return agent.check(s);
    }

    private static Party consignor() {
        return new Party("Bihor Auto Parts SRL", "Oradea", "RO", "RO12345678");
    }

    private static Party consignee() {
        return new Party("Belgrad Auto Delovi DOO", "Beograd", "RS", "RS100200300");
    }

    private static List<Item> items() {
        return List.of(new Item("Discuri frână", "87083010", 20, 4200.0, 3900.0),
                new Item("Filtre ulei", "84212300", 10, 1300.0, 1150.0));
    }

    private static Shipment base() {
        Party carrier = new Party("Trans Crișana SRL", "Oradea", "RO", "RO87654321");
        LocalDate date = LocalDate.of(2026, 12, 10);
        return new Shipment("TEST", List.of(
                new TransportDocument(DocumentType.CMR, "CMR1", date, consignor(), consignee(), carrier,
                        "BH-12-ABC", null, null, "RO", "RS", "Oradea", "Beograd", null, null, null, null,
                        30, 5500.0, null, items()),
                new TransportDocument(DocumentType.INVOICE, "FV1", date, consignor(), consignee(), null,
                        null, null, null, "RO", "RS", null, null, null, null, null, null,
                        30, 5500.0, 5050.0, items()),
                new TransportDocument(DocumentType.PACKING_LIST, "PL1", date, consignor(), consignee(), null,
                        null, null, null, null, null, null, null, null, null, null, null,
                        30, 5500.0, 5050.0, items()),
                new TransportDocument(DocumentType.EXPORT_DECLARATION, "EX1", date, consignor(), consignee(), null,
                        "BH12ABC", null, null, "RO", "RS", null, null, "RO000001", null, null, "RO000005",
                        30, 5500.0, 5050.0, items())));
    }

    private static Shipment withDoc(DocumentType type, UnaryOperator<TransportDocument> change) {
        Shipment s = base();
        return new Shipment(s.id(), s.documents().stream().map(d -> d.type() == type ? change.apply(d) : d).toList());
    }

    private static TransportDocument copy(TransportDocument d, Double gross, Double net) {
        return new TransportDocument(d.type(), d.number(), d.date(), d.consignor(), d.consignee(), d.carrier(),
                d.vehiclePlate(), d.trailerPlate(), d.containerNumbers(), d.countryOfLoading(), d.countryOfDestination(),
                d.placeOfLoading(), d.placeOfDelivery(), d.officeOfDeparture(), d.officeOfDestination(),
                d.officesOfTransit(), d.officeOfExit(), d.totalPackages(), gross, net,
                d.items() == null ? null : d.items().stream()
                        .map(i -> new Item(i.description(), i.hsCode(), i.packages(), i.grossKg(), i.netKg())).toList());
    }

    private static TransportDocument plate(TransportDocument d, String plate) {
        return new TransportDocument(d.type(), d.number(), d.date(), d.consignor(), d.consignee(), d.carrier(),
                plate, d.trailerPlate(), d.containerNumbers(), d.countryOfLoading(), d.countryOfDestination(),
                d.placeOfLoading(), d.placeOfDelivery(), d.officeOfDeparture(), d.officeOfDestination(),
                d.officesOfTransit(), d.officeOfExit(), d.totalPackages(), d.totalGrossKg(), d.totalNetKg(), d.items());
    }

    private static TransportDocument offices(TransportDocument d, String dep, String exit, String dest, List<String> transit) {
        return new TransportDocument(d.type(), d.number(), d.date(), d.consignor(), d.consignee(), d.carrier(),
                d.vehiclePlate(), d.trailerPlate(), d.containerNumbers(), d.countryOfLoading(), d.countryOfDestination(),
                d.placeOfLoading(), d.placeOfDelivery(), dep, dest, transit, exit,
                d.totalPackages(), d.totalGrossKg(), d.totalNetKg(), d.items());
    }

    private static TransportDocument consignorName(TransportDocument d, String name) {
        Party p = new Party(name, d.consignor().address(), d.consignor().country(), d.consignor().vatOrEori());
        return new TransportDocument(d.type(), d.number(), d.date(), p, d.consignee(), d.carrier(),
                d.vehiclePlate(), d.trailerPlate(), d.containerNumbers(), d.countryOfLoading(), d.countryOfDestination(),
                d.placeOfLoading(), d.placeOfDelivery(), d.officeOfDeparture(), d.officeOfDestination(),
                d.officesOfTransit(), d.officeOfExit(), d.totalPackages(), d.totalGrossKg(), d.totalNetKg(), d.items());
    }
}
