package ro.vamal.agent;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import ro.vamal.agent.model.Shipment;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

/** Citește un dosar de transport din JSON. */
public final class ShipmentLoader {

    public static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private ShipmentLoader() {
    }

    public static Shipment load(Path path) throws IOException {
        return MAPPER.readValue(path.toFile(), Shipment.class);
    }

    public static Shipment load(InputStream in) throws IOException {
        return MAPPER.readValue(in, Shipment.class);
    }
}
