package com.rulesninja.rules.engine.adaptors;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.rulesninja.rules.engine.adaptors.model.DecisionModelResults;
import com.rulesninja.rules.engine.adaptors.model.RuleResults;

public class AdaptorsTest {

    public static class Account {
        private double balance;
        private String status = "";
        public Account() { }
        public Account(double balance) { this.balance = balance; }
        public double getBalance() { return balance; }
        public void setBalance(double balance) { this.balance = balance; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
    }

    private final RuleEngineAdaptor rules = new RuleEngineAdaptor();
    private final DecisionModelAdaptor decisions = new DecisionModelAdaptor();

    @Test
    void statelessRules() throws Exception {
        Account account = new Account(-5);
        RuleResults results = rules.execute("adaptor-rules-stateless", Map.of("a", account));
        assertEquals("OVERDRAWN", account.getStatus());
        assertEquals(1, results.getFiredRuleCount());
        assertEquals("Overdrawn", results.getRulesFired().get(0));
    }

    @Test
    void statefulRules() throws Exception {
        Account account = new Account(10);
        RuleResults results = rules.execute("adaptor-rules-stateful", Map.of("a", account));
        assertEquals("OK", account.getStatus());
        assertEquals(1, results.getFiredRuleCount());
    }

    @Test
    void statelessRuleflowRunsGroupsInProcessOrder() throws Exception {
        Account account = new Account(1);
        RuleResults results = rules.execute("adaptor-ruleflow", Map.of("a", account));
        assertEquals("12", account.getStatus());
        assertEquals(java.util.List.of("Step One", "Step Two"), results.getRulesFired());
    }

    @Test
    void ruleflowOnStatelessSessionFailsClearly() {
        var props = new com.rulesninja.rules.engine.adaptors.model.RuleSetProperties();
        props.setName("x");
        props.setKieBaseName("adaptor-rules");
        props.setKieSessionName("adaptor-rules-stateless");
        props.setRuleFlowName("adaptors.ruleflow.steps");
        assertThrows(IllegalArgumentException.class, () -> rules.execute(props, Map.of("a", new Account(1)), Map.of()));
    }

    @Test
    void decisionModel() throws Exception {
        DecisionModelResults results = decisions.execute("adaptor-dmn", Map.of("Name", "Ninja"));
        assertFalse(results.hasErrors(), results.getMessages().toString());
        assertEquals("Hello Ninja", results.getResults().get(0).getResult());
    }

    @Test
    void decisionModelRepeatedCallsDoNotAccumulateListeners() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertFalse(decisions.execute("adaptor-dmn", Map.of("Name", "x" + i)).hasErrors());
        }
    }

    @Test
    void unknownKieBaseFailsClearly() {
        var props = new com.rulesninja.rules.engine.adaptors.model.RuleSetProperties();
        props.setName("x");
        props.setKieBaseName("nope");
        props.setKieSessionName("nope");
        assertThrows(IllegalArgumentException.class, () -> rules.execute(props, Map.of(), Map.of()));
    }
}
