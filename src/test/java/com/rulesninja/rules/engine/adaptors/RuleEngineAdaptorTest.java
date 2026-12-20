package com.rulesninja.rules.engine.adaptors;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import com.rulesninja.rules.engine.adaptors.AdaptorsTest.Account;
import com.rulesninja.rules.engine.adaptors.model.KieContainerType;
import com.rulesninja.rules.engine.adaptors.model.KieSessionType;
import com.rulesninja.rules.engine.adaptors.model.RuleResults;
import com.rulesninja.rules.engine.adaptors.model.RuleSetProperties;

class RuleEngineAdaptorTest {

    private final RuleEngineAdaptor adaptor = new RuleEngineAdaptor();

    private static RuleSetProperties properties(String base, String session) {
        RuleSetProperties p = new RuleSetProperties();
        p.setName("test");
        p.setKieBaseName(base);
        p.setKieSessionName(session);
        return p;
    }

    // --- results ---------------------------------------------------------------------------------------------

    @Test
    void resultsCarryTheUpdatedFactsAndTimings() throws Exception {
        Account account = new Account(-20);
        RuleResults results = adaptor.execute("adaptor-rules-stateless", Map.of("a", account));

        assertEquals(List.of(account), results.getFacts());
        assertTrue(results.getGlobals().isEmpty());
        assertNotNull(results.getExecutionDuration());
        assertTrue(results.getExecutionDuration().getMilliseconds() >= 0);
        String stamp = "\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}";
        assertTrue(results.getStartedOn().matches(stamp), results.getStartedOn());
        assertTrue(results.getCompletedOn().matches(stamp), results.getCompletedOn());
        assertTrue(results.getStartedOn().compareTo(results.getCompletedOn()) <= 0);
    }

    @Test
    void noFactsMeansNoRulesFire() throws Exception {
        RuleResults results = adaptor.execute("adaptor-rules-stateless", Map.of());
        assertEquals(0, results.getFiredRuleCount());
        assertTrue(results.getRulesFired().isEmpty());
    }

    @Test
    void eachFactIsMatchedByItsOwnRule() throws Exception {
        Account overdrawn = new Account(-1);
        Account inCredit = new Account(1);
        RuleResults results = adaptor.execute("adaptor-rules-stateless", Map.of("a", overdrawn, "b", inCredit));
        assertEquals("OVERDRAWN", overdrawn.getStatus());
        assertEquals("OK", inCredit.getStatus());
        assertEquals(2, results.getFiredRuleCount());
    }

    @Test
    void theZeroBoundaryIsInCredit() throws Exception {
        Account account = new Account(0);
        adaptor.execute("adaptor-rules-stateless", Map.of("a", account));
        assertEquals("OK", account.getStatus());
    }

    @Test
    void withoutTraceTheResultDoesNotListFiredRules() throws Exception {
        Account account = new Account(-1);
        RuleResults results = adaptor.execute("adaptor-rules-untraced", Map.of("a", account));
        assertEquals("OVERDRAWN", account.getStatus(), "the rule still fires");
        assertEquals(0, results.getFiredRuleCount());
        assertTrue(results.getRulesFired().isEmpty());
    }

    @Test
    void globalsAreSetBeforeTheRulesFireAndReturnedWithTheResults() throws Exception {
        List<String> audit = new ArrayList<>();
        RuleResults results = adaptor.execute("adaptor-globals", Map.of("a", new Account(42)), Map.of("audit", audit));
        assertEquals(List.of("seen 42.0"), audit);
        assertEquals(List.of(audit), results.getGlobals());
    }

    // --- every listener switched on -------------------------------------------------------------------------

    @Test
    void listenersDoNotChangeTheOutcomeOfAStatelessRun() throws Exception {
        Account account = new Account(-3);
        RuleResults results = adaptor.execute("adaptor-rules-listeners", Map.of("a", account));
        assertEquals("OVERDRAWN", account.getStatus());
        assertEquals(List.of("Overdrawn"), results.getRulesFired());
    }

    @Test
    void listenersDoNotChangeTheOutcomeOfARuleflow() throws Exception {
        Account account = new Account(1);
        RuleResults results = adaptor.execute("adaptor-ruleflow-listeners", Map.of("a", account));
        assertEquals("12", account.getStatus());
        assertEquals(List.of("Step One", "Step Two"), results.getRulesFired());
    }

    // --- the same call, many times, from many threads ----------------------------------------------------------

    @Test
    void aStatelessRulesetCanBeCalledFromManyThreads() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<String>> calls = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                final double balance = (i % 2 == 0) ? -i - 1 : i;
                calls.add(pool.submit((Callable<String>) () -> {
                    Account account = new Account(balance);
                    adaptor.execute("adaptor-rules-stateless", Map.of("a", account));
                    return account.getStatus();
                }));
            }
            for (int i = 0; i < calls.size(); i++) {
                assertEquals(i % 2 == 0 ? "OVERDRAWN" : "OK", calls.get(i).get(), "call " + i);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aRuleflowCanBeCalledFromManyThreads() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<String>> calls = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                calls.add(pool.submit((Callable<String>) () -> {
                    Account account = new Account(1);
                    adaptor.execute("adaptor-ruleflow", Map.of("a", account));
                    return account.getStatus();
                }));
            }
            for (Future<String> call : calls) {
                assertEquals("12", call.get());
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // --- things that go wrong ---------------------------------------------------------------------------------

    @Test
    void aRulesetThatIsNotConfiguredNamesTheMissingProperty() {
        NoSuchElementException e = assertThrows(NoSuchElementException.class, () -> adaptor.execute("no-such-ruleset", Map.of()));
        assertTrue(e.getMessage().contains("no-such-ruleset.kie-base.name"), e.getMessage());
    }

    @Test
    void aRulesetWithoutASessionNameIsRejected() {
        NoSuchElementException e = assertThrows(NoSuchElementException.class, () -> adaptor.execute("adaptor-no-session-name", Map.of()));
        assertTrue(e.getMessage().contains("kie-session.name"), e.getMessage());
    }

    @Test
    void anUnknownSessionTypeInConfigurationIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> adaptor.execute("adaptor-bad-session-type", Map.of()));
    }

    @Test
    void anUnknownStatelessSessionNameIsRejectedClearly() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> adaptor.execute("adaptor-unknown-session", Map.of()));
        assertTrue(e.getMessage().contains("no-such-session"), e.getMessage());
    }

    @Test
    void anUnknownStatefulSessionNameIsRejectedClearly() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> adaptor.execute("adaptor-unknown-session-stateful", Map.of()));
        assertTrue(e.getMessage().contains("no-such-session"), e.getMessage());
    }

    @Test
    void anUnknownKieBaseIsRejectedClearly() {
        RuleSetProperties p = properties("no-such-base", "x");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> adaptor.execute(p, Map.of(), Map.of()));
        assertTrue(e.getMessage().contains("no-such-base"), e.getMessage());
    }

    @Test
    void aRuleflowOnAStatelessSessionSaysWhy() {
        RuleSetProperties p = properties("adaptor-ruleflow", "adaptor-ruleflow-session");
        p.setRuleFlowName("adaptors.ruleflow.steps");
        p.setKieSessionType(KieSessionType.STATELESS);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> adaptor.execute(p, Map.of("a", new Account(1)), Map.of()));
        assertTrue(e.getMessage().contains("STATEFUL") && e.getMessage().contains("adaptors.ruleflow.steps"), e.getMessage());
    }

    @Test
    void aBlankRuleflowNameMeansNoRuleflow() throws Exception {
        RuleSetProperties p = properties("adaptor-rules", "adaptor-rules-stateless");
        p.setRuleFlowName("  ");
        Account account = new Account(-1);
        adaptor.execute(p, Map.of("a", account), Map.of());
        assertEquals("OVERDRAWN", account.getStatus());
    }

    @Test
    void aReleaseIdContainerNeedsAWellFormedReleaseId() {
        for (String bad : new String[] {null, "", "just-one-part", "group:artifact", "a:b:c:d"}) {
            RuleSetProperties p = properties("adaptor-rules", "adaptor-rules-stateless");
            p.setKieContainerType(KieContainerType.RELEASE_ID);
            p.setReleaseId(bad);
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> adaptor.execute(p, Map.of(), Map.of()), "release id: " + bad);
            assertTrue(e.getMessage().contains("groupId:artifactId:version"), e.getMessage());
        }
    }

    @Test
    void aFailingRuleflowStillDisposesTheStatefulSession() throws Exception {
        // Two calls in a row on the same ruleflow: the second only works if the first one cleaned up
        for (int i = 0; i < 3; i++) {
            Account account = new Account(1);
            adaptor.execute("adaptor-ruleflow", Map.of("a", account));
            assertEquals("12", account.getStatus(), "call " + i);
        }
    }
}
