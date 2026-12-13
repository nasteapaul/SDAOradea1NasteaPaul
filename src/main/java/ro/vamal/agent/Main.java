package ro.vamal.agent;

import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.report.Report;
import ro.vamal.agent.report.TextReportPrinter;
import ro.vamal.agent.rules.CheckConfig;
import ro.vamal.agent.rules.CustomsOfficeRegistry;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Utilizare:
 * <pre>
 *   java -jar agent-vamal.jar dosar.json [alt-dosar.json ...] [--json] [--toleranta 0.5]
 *        [--toleranta-kg 1] [--registru birouri.xml|.csv]
 *   java -jar agent-vamal.jar --converteste-registru lista-COL.xml birouri.csv
 * </pre>
 * Cod de ieșire: 0 = fără erori, 1 = există erori, 2 = eroare de utilizare.
 */
public class Main {

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        List<Path> files = new ArrayList<>();
        boolean json = false;
        CheckConfig defaults = CheckConfig.defaults();
        double tolPct = defaults.weightTolerancePercent();
        double tolKg = defaults.weightToleranceKg();
        CustomsOfficeRegistry registry = defaults.officeRegistry();

        if (args.length >= 1 && args[0].equals("--converteste-registru")) {
            if (args.length != 3) {
                usage(out);
                System.exit(2);
            }
            CustomsOfficeRegistry r = CustomsOfficeRegistry.load(Path.of(args[1]));
            if (r.isEmpty()) {
                out.println("Niciun birou vamal găsit în " + args[1]);
                System.exit(2);
            }
            r.writeCsv(Path.of(args[2]));
            out.println(r.size() + " birouri vamale scrise în " + args[2]);
            return;
        }

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--json" -> json = true;
                case "--toleranta" -> tolPct = Double.parseDouble(args[++i]);
                case "--toleranta-kg" -> tolKg = Double.parseDouble(args[++i]);
                case "--registru" -> {
                    registry = CustomsOfficeRegistry.load(Path.of(args[++i]));
                    if (registry.isEmpty()) {
                        out.println("Atenție: niciun birou vamal găsit în " + args[i] + "; se verifică doar formatul codurilor.");
                    }
                }
                case "--fara-registru" -> registry = CustomsOfficeRegistry.empty();
                case "-h", "--help" -> {
                    usage(out);
                    return;
                }
                default -> files.add(Path.of(args[i]));
            }
        }
        if (files.isEmpty()) {
            usage(out);
            System.exit(2);
        }

        CustomsAgent agent = new CustomsAgent(
                new CheckConfig(tolPct, tolKg, defaults.maxRoadPayloadKg(), registry));
        boolean anyErrors = false;
        for (Path f : files) {
            Shipment shipment = ShipmentLoader.load(f);
            Report report = agent.check(shipment);
            anyErrors |= report.hasErrors();
            out.println(json ? ShipmentLoader.MAPPER.writeValueAsString(report) : TextReportPrinter.print(report));
        }
        System.exit(anyErrors ? 1 : 0);
    }

    private static void usage(PrintStream out) {
        out.println("""
                Agent Vamal - verifică concordanța documentelor de transport.

                Utilizare: java -jar agent-vamal.jar <dosar.json> [...] [opțiuni]
                  --json              raport în format JSON
                  --toleranta <p>     toleranța procentuală la greutăți (implicit 0.5)
                  --toleranta-kg <k>  toleranța absolută la greutăți, kg (implicit 1)
                  --registru <fișier> altă listă de birouri vamale: XML-ul oficial EU COL sau CSV (cod;denumire).
                                      Implicit se folosește lista oficială COL inclusă în aplicație.
                  --fara-registru     nu verifica existența birourilor, doar formatul codurilor

                Conversie listă oficială în CSV compact:
                  java -jar agent-vamal.jar --converteste-registru <lista-COL.xml> <birouri.csv>
                """);
    }
}
