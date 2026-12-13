package ro.vamal.agent.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Un document de transport normalizat. Nu toate câmpurile sunt relevante
 * pentru toate tipurile de documente; câmpurile lipsă rămân null.
 */
public record TransportDocument(
        DocumentType type,
        String number,
        LocalDate date,
        Party consignor,
        Party consignee,
        Party carrier,
        String vehiclePlate,
        String trailerPlate,
        List<String> containerNumbers,
        String countryOfLoading,
        String countryOfDestination,
        String placeOfLoading,
        String placeOfDelivery,
        String officeOfDeparture,
        String officeOfDestination,
        List<String> officesOfTransit,
        String officeOfExit,
        Integer totalPackages,
        Double totalGrossKg,
        Double totalNetKg,
        List<Item> items) {

    public List<Item> itemsOrEmpty() {
        return items == null ? List.of() : items;
    }

    public List<String> containersOrEmpty() {
        return containerNumbers == null ? List.of() : containerNumbers;
    }

    public List<String> transitOfficesOrEmpty() {
        return officesOfTransit == null ? List.of() : officesOfTransit;
    }

    /** Etichetă scurtă folosită în raport, ex. "CMR nr. 12345". */
    public String ref() {
        return type + (number != null ? " nr. " + number : "");
    }
}
