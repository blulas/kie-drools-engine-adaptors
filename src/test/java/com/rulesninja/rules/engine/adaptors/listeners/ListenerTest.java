package com.rulesninja.rules.engine.adaptors.listeners;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.kie.api.KieServices;
import org.kie.api.event.process.ProcessVariableChangedEvent;
import org.kie.api.event.rule.ObjectUpdatedEvent;
import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.rule.FactHandle;

import com.rulesninja.rules.engine.adaptors.AdaptorsTest.Account;

/** The listeners only log, so the one thing they must never do is throw into the engine they observe. */
class ListenerTest {

    /** A stand-in for an engine event: a getter returns what the map holds for it, and null when it holds nothing. */
    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, Map<String, Object> values) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "toString": return type.getSimpleName();
                case "hashCode": return 1;
                case "equals": return proxy == args[0];
                default: return values.get(method.getName());
            }
        });
    }

    private KieSession newSession() {
        return KieServices.Factory.get().getKieClasspathContainer().newKieSession("adaptor-rules-stateful");
    }

    @Test
    void traceListenerRecordsRulesInFiringOrder() {
        KieSession session = newSession();
        try {
            RuleEngineTraceListener trace = new RuleEngineTraceListener();
            session.addEventListener(trace);
            session.insert(new Account(-1));
            session.insert(new Account(1));
            session.fireAllRules();
            assertEquals(2, trace.getRulesFired().size());
            assertTrue(trace.getRulesFired().containsAll(List.of("Overdrawn", "InCredit")));
        } finally {
            session.dispose();
        }
    }

    @Test
    void agendaListenerSurvivesAFullRun() {
        KieSession session = newSession();
        try {
            session.addEventListener(new RuleEngineAgendaListener());
            session.insert(new Account(5));
            assertEquals(1, session.fireAllRules());
        } finally {
            session.dispose();
        }
    }

    @Test
    void workingMemoryListenerHandlesInsertUpdateAndDeleteOutsideARule() {
        KieSession session = newSession();
        try {
            session.addEventListener(new RuleEngineWorkingMemoryListener());
            Account account = new Account(5);
            FactHandle handle = session.insert(account);
            // An update made by the caller, not by a rule, has no rule on the event
            account.setBalance(-5);
            assertDoesNotThrow(() -> session.update(handle, account));
            assertDoesNotThrow(() -> session.delete(handle));
        } finally {
            session.dispose();
        }
    }

    @Test
    void workingMemoryListenerToleratesAnUpdateEventWithoutARule() {
        ObjectUpdatedEvent event = fake(ObjectUpdatedEvent.class, Map.of("getObject", "the fact"));
        assertDoesNotThrow(() -> new RuleEngineWorkingMemoryListener().objectUpdated(event));
    }

    @Test
    void processListenerToleratesAVariableSetForTheFirstTime() {
        // The first assignment of a process variable has no old value
        Map<String, Object> values = new HashMap<>();
        values.put("getProcessInstance", fake(org.kie.api.runtime.process.ProcessInstance.class, Map.of()));
        values.put("getVariableId", "claim");
        values.put("getVariableInstanceId", "claim");
        values.put("getOldValue", null);
        values.put("getNewValue", "value");
        ProcessVariableChangedEvent event = fake(ProcessVariableChangedEvent.class, values);

        ProcessEventListener listener = new ProcessEventListener();
        assertDoesNotThrow(() -> listener.beforeVariableChanged(event));
        assertDoesNotThrow(() -> listener.afterVariableChanged(event));
    }

    @Test
    void processListenerToleratesAVariableSetToNull() {
        Map<String, Object> values = new HashMap<>();
        values.put("getProcessInstance", fake(org.kie.api.runtime.process.ProcessInstance.class, Map.of()));
        values.put("getVariableId", "claim");
        values.put("getVariableInstanceId", "claim");
        values.put("getOldValue", "value");
        values.put("getNewValue", null);
        ProcessVariableChangedEvent event = fake(ProcessVariableChangedEvent.class, values);
        assertDoesNotThrow(() -> new ProcessEventListener().afterVariableChanged(event));
    }

    @Test
    void decisionModelListenerLogsWithoutTouchingTheEvaluation() {
        DecisionModelEventListener listener = new DecisionModelEventListener();
        assertDoesNotThrow(listener::cleanup);
        assertDoesNotThrow(() -> listener.beforeEvaluateAll(null));
        assertDoesNotThrow(() -> listener.afterEvaluateAll(null));
        assertDoesNotThrow(() -> listener.beforeEvaluateDecision(null));
        assertDoesNotThrow(() -> listener.afterEvaluateDecisionTable(null));
    }
}
