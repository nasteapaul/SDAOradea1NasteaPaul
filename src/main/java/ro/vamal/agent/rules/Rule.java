package ro.vamal.agent.rules;

import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Shipment;

import java.util.List;

/** O regulă de verificare aplicată pe întregul dosar de transport. */
public interface Rule {
    String name();

    List<Finding> check(Shipment shipment, CheckConfig config);
}
