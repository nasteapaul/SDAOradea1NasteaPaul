package ro.vamal.agent.rules;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Registru local de birouri vamale (cod -> denumire), încărcat din CSV:
 * {@code cod;denumire}. Liniile care încep cu '#' sunt ignorate.
 * Lista oficială este EU Customs Office List (COL); fișierul inclus conține doar exemple.
 */
public final class CustomsOfficeRegistry {

    private final Map<String, String> offices;

    private CustomsOfficeRegistry(Map<String, String> offices) {
        this.offices = Collections.unmodifiableMap(offices);
    }

    public static CustomsOfficeRegistry empty() {
        return new CustomsOfficeRegistry(Map.of());
    }

    public static CustomsOfficeRegistry loadDefault() {
        try (InputStream in = CustomsOfficeRegistry.class.getResourceAsStream("/customs-offices.csv")) {
            return in == null ? empty() : parse(in);
        } catch (IOException e) {
            return empty();
        }
    }

    public static CustomsOfficeRegistry load(Path csv) throws IOException {
        try (InputStream in = Files.newInputStream(csv)) {
            return parse(in);
        }
    }

    private static CustomsOfficeRegistry parse(InputStream in) throws IOException {
        Map<String, String> map = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = line.split(";", 2);
                map.put(parts[0].strip().toUpperCase(), parts.length > 1 ? parts[1].strip() : "");
            }
        }
        return new CustomsOfficeRegistry(map);
    }

    public boolean isEmpty() {
        return offices.isEmpty();
    }

    public boolean contains(String code) {
        return code != null && offices.containsKey(code.strip().toUpperCase());
    }

    public Optional<String> nameOf(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(offices.get(code.strip().toUpperCase()));
    }
}
