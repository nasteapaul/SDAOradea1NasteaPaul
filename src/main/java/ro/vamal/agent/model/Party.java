package ro.vamal.agent.model;

/** Expeditor / destinatar / transportator. */
public record Party(String name, String address, String country, String vatOrEori) {
}
