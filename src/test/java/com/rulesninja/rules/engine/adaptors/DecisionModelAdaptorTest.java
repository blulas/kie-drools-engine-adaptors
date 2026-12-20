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

import com.rulesninja.rules.engine.adaptors.model.DecisionModelProperties;
import com.rulesninja.rules.engine.adaptors.model.DecisionModelResults;
import com.rulesninja.rules.engine.adaptors.model.KieContainerType;

class DecisionModelAdaptorTest {

    private final DecisionModelAdaptor adaptor = new DecisionModelAdaptor();

    private static final String NAMESPACE = "https://rulesninja.com/rules/test/greeting";

    private static DecisionModelProperties properties() {
        DecisionModelProperties p = new DecisionModelProperties();
        p.setName("test");
        p.setKieBaseName("adaptor-dmn");
        p.setModelName("Greeting");
        p.setModelNamespace(NAMESPACE);
        return p;
    }

    @Test
    void resultsNameTheDecisionAndCarryItsValue() throws Exception {
        DecisionModelResults results = adaptor.execute("adaptor-dmn", Map.of("Name", "Barry"));
        assertFalse(results.hasErrors(), results.getMessages().toString());
        assertTrue(results.getMessages().isEmpty());
        assertEquals(1, results.getResults().size());
        assertEquals("Greeting", results.getResults().get(0).getDecision());
        assertEquals("Hello Barry", results.getResults().get(0).getResult());
    }

    @Test
    void timingsAreFilledIn() throws Exception {
        DecisionModelResults results = adaptor.execute("adaptor-dmn", Map.of("Name", "x"));
        assertTrue(results.getStartedOn().matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"), results.getStartedOn());
        assertNotNull(results.getCompletedOn());
        assertNotNull(results.getExecutionDuration());
    }

    @Test
    void theListenerFlagCanBeOffWithoutChangingTheAnswer() throws Exception {
        DecisionModelProperties p = properties();
        p.setListenerEnabled(false);
        assertEquals("Hello off", adaptor.execute(p, Map.of("Name", "off")).getResults().get(0).getResult());
        p.setListenerEnabled(true);
        assertEquals("Hello on", adaptor.execute(p, Map.of("Name", "on")).getResults().get(0).getResult());
    }

    @Test
    void aMissingInputIsReportedAsAnError() throws Exception {
        DecisionModelResults results = adaptor.execute("adaptor-dmn", Map.of());
        assertTrue(results.hasErrors());
        assertTrue(results.getMessages().stream().anyMatch(m -> m.contains("REQ_NOT_FOUND") && m.contains("'Name'")), results.getMessages().toString());
        assertNull(results.getResults().get(0).getResult());
    }

    @Test
    void anInputOfTheWrongTypeGivesANullResultWithoutAnError() throws Exception {
        // FEEL turns a type mismatch ("Hello " + 5) into null instead of failing, so the engine reports no error.
        // Callers that must not accept that have to check for null results themselves.
        DecisionModelResults results = adaptor.execute("adaptor-dmn", Map.of("Name", 5));
        assertFalse(results.hasErrors());
        assertTrue(results.getMessages().isEmpty());
        assertNull(results.getResults().get(0).getResult());
    }

    @Test
    void anUnknownModelNamesWhatWasAskedFor() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> adaptor.execute("adaptor-dmn-unknown-model", Map.of()));
        assertTrue(e.getMessage().contains("Nope"), e.getMessage());
    }

    @Test
    void anUnknownKieBaseNamesWhatWasAskedFor() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> adaptor.execute("adaptor-dmn-unknown-base", Map.of()));
        assertTrue(e.getMessage().contains("no-such-base"), e.getMessage());
    }

    @Test
    void aDecisionModelThatIsNotConfiguredNamesTheMissingProperty() {
        NoSuchElementException e = assertThrows(NoSuchElementException.class, () -> adaptor.execute("no-such-model", Map.of()));
        assertTrue(e.getMessage().contains("no-such-model.kie-base.name"), e.getMessage());
    }

    @Test
    void aReleaseIdContainerNeedsAWellFormedReleaseId() {
        for (String bad : new String[] {null, "", "one", "a:b"}) {
            DecisionModelProperties p = properties();
            p.setKieContainerType(KieContainerType.RELEASE_ID);
            p.setReleaseId(bad);
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> adaptor.execute(p, Map.of()), "release id: " + bad);
            assertTrue(e.getMessage().contains("groupId:artifactId:version"), e.getMessage());
        }
    }

    @Test
    void aModelCanBeEvaluatedFromManyThreadsWithTheListenerOn() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Object>> calls = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                final String name = "n" + i;
                calls.add(pool.submit((Callable<Object>) () -> adaptor.execute("adaptor-dmn", Map.of("Name", name)).getResults().get(0).getResult()));
            }
            for (int i = 0; i < calls.size(); i++) {
                assertEquals("Hello n" + i, calls.get(i).get(), "call " + i);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
