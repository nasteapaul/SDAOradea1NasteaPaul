package ro.vamal.agent.rules;

/**
 * Parametrii verificării.
 *
 * @param weightTolerancePercent abatere procentuală acceptată între greutăți (ex. 0.5 = 0,5%)
 * @param weightToleranceKg      abatere absolută acceptată, în kg (se aplică maximul dintre cele două)
 * @param maxRoadPayloadKg       încărcătură maximă plauzibilă pentru un camion (avertisment peste)
 * @param officeRegistry         registrul de birouri vamale (implicit lista oficială COL inclusă; gol = doar formatul codului)
 */
public record CheckConfig(
        double weightTolerancePercent,
        double weightToleranceKg,
        double maxRoadPayloadKg,
        CustomsOfficeRegistry officeRegistry) {

    public static CheckConfig defaults() {
        return new CheckConfig(0.5, 1.0, 24_000, CustomsOfficeRegistry.bundled());
    }

    /** Toleranța în kg pentru o greutate de referință dată. */
    public double toleranceFor(double referenceKg) {
        return Math.max(weightToleranceKg, Math.abs(referenceKg) * weightTolerancePercent / 100.0);
    }
}
