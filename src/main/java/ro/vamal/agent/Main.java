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
 *        [--toleranta-kg 1] [--registru birouri.csv]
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

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--json" -> json = true;
                case "--toleranta" -> tolPct = Double.parseDouble(args[++i]);
                case "--toleranta-kg" -> tolKg = Double.parseDouble(args[++i]);
                case "--registru" -> registry = CustomsOfficeRegistry.load(Path.of(args[++i]));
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
                  --registru <csv>    registru birouri vamale (cod;denumire)
                """);
    }
}
