package ro.vamal.agent.model;

/** O poziție de marfă dintr-un document. Greutățile sunt în kg. */
public record Item(
        String description,
        String hsCode,
        Integer packages,
        Double grossKg,
        Double netKg) {
}
