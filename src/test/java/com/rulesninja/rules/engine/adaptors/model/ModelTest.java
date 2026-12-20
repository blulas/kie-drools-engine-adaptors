package com.rulesninja.rules.engine.adaptors.model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ModelTest {

    @Test
    void ruleSetDefaultsAreSafe() {
        RuleSetProperties p = new RuleSetProperties();
        assertEquals(KieSessionType.STATELESS, p.getKieSessionType());
        assertEquals(KieContainerType.CLASSPATH, p.getKieContainerType());
        assertFalse(p.isRuleTraceEnabled());
        assertFalse(p.isRuleAgendaListenerEnabled());
        assertFalse(p.isRuleWorkingMemoryListenerEnabled());
        assertFalse(p.isProcessListenerEnabled());
        assertNull(p.getRuleFlowName());
        assertNull(p.getReleaseId());
    }

    @Test
    void ruleSetToStringNamesEveryField() {
        RuleSetProperties p = new RuleSetProperties();
        p.setName("claims");
        p.setKieBaseName("base");
        p.setKieSessionName("session");
        p.setRuleFlowName("flow");
        p.setRuleFlowGroup("group");
        p.setRuleTraceEnabled(true);
        String text = p.toString();
        for (String expected : new String[] {"name=claims", "kieBaseName=base", "kieSessionName=session", "ruleFlowName=flow",
                "ruleFlowGroup=group", "ruleTraceEnabled=true", "kieSessionType=STATELESS"}) {
            assertTrue(text.contains(expected), "missing '" + expected + "' in " + text);
        }
    }

    @Test
    void booleanAccessorsAgreeForBothNamingStyles() {
        RuleSetProperties p = new RuleSetProperties();
        p.setRuleAgendaListenerEnabled(true);
        p.setRuleWorkingMemoryListenerEnabled(true);
        p.setProcessListenerEnabled(true);
        p.setRuleTraceEnabled(true);
        assertTrue(p.getRuleAgendaListenerEnabled() && p.isRuleAgendaListenerEnabled());
        assertTrue(p.getRuleWorkingMemoryListenerEnabled() && p.isRuleWorkingMemoryListenerEnabled());
        assertTrue(p.getProcessListenerEnabled() && p.isProcessListenerEnabled());
        assertTrue(p.getRuleTraceEnabled() && p.isRuleTraceEnabled());

        DecisionModelProperties d = new DecisionModelProperties();
        d.setListenerEnabled(true);
        assertTrue(d.getListenerEnabled() && d.isListenerEnabled());
    }

    @Test
    void decisionModelPropertiesDefaultAndDescribeThemselves() {
        DecisionModelProperties d = new DecisionModelProperties();
        assertEquals(KieContainerType.CLASSPATH, d.getKieContainerType());
        assertFalse(d.isListenerEnabled());
        d.setName("core-banking");
        d.setModelName("Core Banking");
        d.setModelNamespace("urn:ns");
        String text = d.toString();
        assertTrue(text.startsWith("[DecisionModelProperties"), "wrong class name in: " + text);
        assertTrue(text.contains("modelName=Core Banking") && text.contains("modelNamespace=urn:ns"), text);
    }

    @Test
    void resultsStartEmptyAndDoNotShareLists() {
        RuleResults a = new RuleResults();
        RuleResults b = new RuleResults();
        a.getRulesFired().add("r");
        a.getFacts().add("f");
        a.getGlobals().add("g");
        assertTrue(b.getRulesFired().isEmpty() && b.getFacts().isEmpty() && b.getGlobals().isEmpty());
        assertEquals(0, b.getFiredRuleCount());

        DecisionModelResults c = new DecisionModelResults();
        DecisionModelResults d = new DecisionModelResults();
        c.getResults().add(new DecisionResult());
        c.getMessages().add("m");
        assertTrue(d.getResults().isEmpty() && d.getMessages().isEmpty());
        assertFalse(d.hasErrors());
    }

    @Test
    void decisionResultToStringShowsNameAndValue() {
        DecisionResult r = new DecisionResult();
        r.setDecision("Monthly Fee");
        r.setResult(12);
        assertEquals("[decision name=Monthly Fee, result=12]", r.toString());
    }

    @Test
    void executionDurationDefaultsToZeroAndPrintsEveryUnit() {
        ExecutionDuration e = new ExecutionDuration();
        assertEquals("days=0, hours=0, minutes=0, seconds=0, milliseconds=0", e.toString());
        e.setSeconds(4);
        e.setMilliseconds(4001);
        assertTrue(e.toString().contains("seconds=4") && e.toString().contains("milliseconds=4001"));
    }

    @Test
    void ruleResultsToStringListsFiredRules() {
        RuleResults r = new RuleResults();
        r.setFiredRuleCount(2);
        r.getRulesFired().add("A");
        r.getRulesFired().add("B");
        assertTrue(r.toString().contains("firedRuleCount=2") && r.toString().contains("[A, B]"), r.toString());
    }
}
