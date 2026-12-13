package ro.vamal.agent.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainerCheckDigitTest {

    @Test
    void cifraDeControlCorecta() {
        assertTrue(TransportDetailsRule.iso6346CheckDigitOk("CSQU3054383"));
        assertTrue(TransportDetailsRule.iso6346CheckDigitOk("MSKU9070323"));
    }

    @Test
    void cifraDeControlGresita() {
        assertFalse(TransportDetailsRule.iso6346CheckDigitOk("CSQU3054384"));
    }
}
