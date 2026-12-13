package ro.vamal.agent;

import ro.vamal.agent.model.Finding;
import ro.vamal.agent.model.Shipment;
import ro.vamal.agent.report.Report;
import ro.vamal.agent.rules.CheckConfig;
import ro.vamal.agent.rules.CustomsOfficeRule;
import ro.vamal.agent.rules.GoodsRule;
import ro.vamal.agent.rules.PackageCountRule;
import ro.vamal.agent.rules.PartiesRule;
import ro.vamal.agent.rules.RequiredFieldsRule;
import ro.vamal.agent.rules.Rule;
import ro.vamal.agent.rules.TransportDetailsRule;
import ro.vamal.agent.rules.WeightConsistencyRule;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Agentul vamal: aplică toate regulile pe un dosar și produce raportul. */
public class CustomsAgent {

    private final List<Rule> rules;
    private final CheckConfig config;

    public CustomsAgent(CheckConfig config) {
        this(config, defaultRules());
    }

    public CustomsAgent(CheckConfig config, List<Rule> rules) {
        this.config = config;
        this.rules = List.copyOf(rules);
    }

    public static List<Rule> defaultRules() {
        return List.of(
                new RequiredFieldsRule(),
                new WeightConsistencyRule(),
                new PackageCountRule(),
                new TransportDetailsRule(),
                new PartiesRule(),
                new CustomsOfficeRule(),
                new GoodsRule());
    }

    public Report check(Shipment shipment) {
        List<Finding> findings = new ArrayList<>();
        for (Rule rule : rules) {
            findings.addAll(rule.check(shipment, config));
        }
        findings.sort(Comparator.comparing(Finding::severity).thenComparing(Finding::category));
        return new Report(shipment.id(), shipment.documentsOrEmpty().size(), findings);
    }
}
