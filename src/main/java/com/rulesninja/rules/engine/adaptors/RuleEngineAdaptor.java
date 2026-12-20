package com.rulesninja.rules.engine.adaptors;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.smallrye.config.SmallRyeConfig;
import org.eclipse.microprofile.config.ConfigProvider;

import org.kie.api.KieServices;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.StatelessKieSession;
import org.kie.api.command.Command;
import org.kie.internal.command.CommandFactory;

import com.rulesninja.rules.engine.adaptors.model.ExecutionDuration;
import com.rulesninja.rules.engine.adaptors.model.RuleResults;
import com.rulesninja.rules.engine.adaptors.model.RuleSetProperties;
import com.rulesninja.rules.engine.adaptors.model.KieSessionType;
import com.rulesninja.rules.engine.adaptors.model.KieContainerType;
import com.rulesninja.rules.engine.adaptors.listeners.RuleEngineTraceListener;
import com.rulesninja.rules.engine.adaptors.listeners.RuleEngineAgendaListener;
import com.rulesninja.rules.engine.adaptors.listeners.RuleEngineWorkingMemoryListener;
import com.rulesninja.rules.engine.adaptors.listeners.ProcessEventListener;

public class RuleEngineAdaptor {

    private static final Logger logger = LoggerFactory.getLogger(RuleEngineAdaptor.class);

    private static final String DATE_TIME_FORMAT        = "yyyy-MM-dd HH:mm:ss";
    private static final String KIE_BASE_NAME           = "kie-base.name";
    private static final String RELEASE_ID              = "release.id";
    private static final String KIE_SESSION_NAME        = "kie-session.name";
    private static final String KIE_SESSION_TYPE        = "kie-session.type";
    private static final String KIE_CONTAINER_TYPE      = "kie-container.type";
    private static final String ENABLE_RULE_TRACE       = "enable.rule.trace";
    private static final String ENABLE_AGENDA_LISTENER  = "enable.agenda.listener";
    private static final String ENABLE_WM_LISTENER      = "enable.working-memory.listener";
    private static final String ENABLE_PROCESS_LISTENER = "enable.process.listener";
    private static final String RULEFLOW_NAME           = "ruleflow.name";

    // Containers built from a release id are expensive, so they are created once and reused
    private static final Map<String, KieContainer> RELEASE_ID_CONTAINERS = new ConcurrentHashMap<>();

    public RuleResults execute(final String ruleSetName, Map<String,Object> facts) throws Exception {

        Map<String, Object> globals = new HashMap<String, Object>();
        return execute(ruleSetName, facts, globals);
    }

    public RuleResults execute(final String ruleSetName, Map<String,Object> facts, Map<String,Object> globals) throws Exception {

        // Load all the properties we need for execution
        logger.debug("Loading ruleset properties for: " + ruleSetName);

        // Load from various property files in the classpath 
        var smallRyeConfig = ConfigProvider.getConfig().unwrap(SmallRyeConfig.class);

        // Package as a set of properties for the ruleset
        RuleSetProperties properties = new RuleSetProperties();
        properties.setName(ruleSetName);
        properties.setReleaseId(smallRyeConfig.getOptionalValue(ruleSetName + "." + RELEASE_ID, String.class).orElse(null));
        properties.setKieBaseName(smallRyeConfig.getValue(ruleSetName + "." + KIE_BASE_NAME, String.class));
        properties.setKieSessionName(smallRyeConfig.getValue(ruleSetName + "." + KIE_SESSION_NAME, String.class));
        properties.setKieSessionType(smallRyeConfig.getOptionalValue(ruleSetName + "." + KIE_SESSION_TYPE, KieSessionType.class).orElse(KieSessionType.STATELESS));
        properties.setKieContainerType(smallRyeConfig.getOptionalValue(ruleSetName + "." + KIE_CONTAINER_TYPE, KieContainerType.class).orElse(KieContainerType.CLASSPATH));
        properties.setRuleFlowName(smallRyeConfig.getOptionalValue(ruleSetName + "." + RULEFLOW_NAME, String.class).orElse(null));
        properties.setRuleTraceEnabled(smallRyeConfig.getOptionalValue(ruleSetName + "." + ENABLE_RULE_TRACE, Boolean.class).orElse(false));
        properties.setRuleAgendaListenerEnabled(smallRyeConfig.getOptionalValue(ruleSetName + "." + ENABLE_AGENDA_LISTENER, Boolean.class).orElse(false));
        properties.setRuleWorkingMemoryListenerEnabled(smallRyeConfig.getOptionalValue(ruleSetName + "." + ENABLE_WM_LISTENER, Boolean.class).orElse(false));
        properties.setProcessListenerEnabled(smallRyeConfig.getOptionalValue(ruleSetName + "." + ENABLE_PROCESS_LISTENER, Boolean.class).orElse(false));

        return execute(properties, facts, globals);
    }

    public RuleResults execute(final RuleSetProperties properties, Map<String,Object> facts, Map<String,Object> globals) throws Exception {

        // Mark the start time
        LocalDateTime startedOn = LocalDateTime.now();
        logger.debug("Executing ruleset: name=" + properties.getName() + "...");

        // Create the kieSesion, kieContainer, and kieBase
        logger.debug("Creating KIE services and container objects for kieBase=" + properties.getKieBaseName()  + "...");
        KieServices kieServices = KieServices.Factory.get();
        KieContainer kieContainer = createKieContainer(kieServices, properties.getKieContainerType(), properties.getReleaseId());
        if (!kieContainer.getKieBaseNames().contains(properties.getKieBaseName())) {
            throw new IllegalArgumentException("Unknown KIE base: " + properties.getKieBaseName());
        }

        // Prepare the facts for the engine
        List<Command> commands = new ArrayList<Command>();

        logger.debug("Inserting facts into rule engine instance...");
        for (Map.Entry<String, Object> fact : facts.entrySet()) {

            logger.debug("Fact: key=" + fact.getKey() + ", value=" + fact.getValue());
            commands.add(CommandFactory.newInsert(fact.getValue(), fact.getKey()));
        }

        // Add global variables
        logger.debug("Inserting global variables into rule engine instance...");
        for (Map.Entry<String, Object> global : globals.entrySet()) {

            logger.debug("Global variable: key=" + global.getKey() + ", value=" + global.getValue());
            commands.add(CommandFactory.newSetGlobal(global.getKey(), global.getValue()));
        }

        // Stateless BPMN (ruleflow): the process orchestrates the rule groups, so it starts after the facts are in
        // working memory.  Rules fire as the process activates each ruleflow group, and the session ends when the
        // process does, so there is no separate fireAllRules (it would run against a disposed session).
        if (properties.getRuleFlowName() != null && !properties.getRuleFlowName().isBlank()) {

            // A StatelessKieSession always fires all rules after the batch, which fails once the process has ended the
            // session.  A ruleflow therefore runs in a STATEFUL session that the adaptor creates and disposes per call.
            if (properties.getKieSessionType() != KieSessionType.STATEFUL) {
                throw new IllegalArgumentException("A ruleflow (" + properties.getRuleFlowName() + ") requires a STATEFUL kie-session, but "
                    + properties.getKieSessionName() + " is " + properties.getKieSessionType());
            }

            logger.debug("Starting ruleflow: " + properties.getRuleFlowName() + "...");
            commands.add(CommandFactory.newStartProcess(properties.getRuleFlowName()));
        } else {
            commands.add(CommandFactory.newFireAllRules());
        }

        // Execute the session
        RuleResults results = executeSession(kieContainer, properties, commands, startedOn);

        // Add the updated facts
        for (Map.Entry<String, Object> fact : facts.entrySet()) {
            results.getFacts().add(fact.getValue());
        }

        // Add the updated globals
        for (Map.Entry<String, Object> global : globals.entrySet()) {
            results.getGlobals().add(global.getValue());
        }

        // Return the results
        return results;
    }

    private RuleResults executeSession(final KieContainer kieContainer, final RuleSetProperties properties, List<Command> commands, LocalDateTime startedOn) throws Exception {

        logger.debug("Creating KIE session: name=" + properties.getKieSessionName() + ", type=" + properties.getKieSessionType() + "...");
        RuleEngineTraceListener ruleEngineTraceListener = new RuleEngineTraceListener();

        if (properties.getKieSessionType() == KieSessionType.STATELESS) {

            StatelessKieSession kieSession = kieContainer.newStatelessKieSession(properties.getKieSessionName());
            if (kieSession == null) {
                throw new IllegalArgumentException("Unknown KIE session: " + properties.getKieSessionName());
            }

            if (properties.isRuleTraceEnabled()) kieSession.addEventListener(ruleEngineTraceListener);
            if (properties.isRuleAgendaListenerEnabled()) kieSession.addEventListener(new RuleEngineAgendaListener());
            if (properties.isRuleWorkingMemoryListenerEnabled()) kieSession.addEventListener(new RuleEngineWorkingMemoryListener());
            if (properties.isProcessListenerEnabled()) kieSession.addEventListener(new ProcessEventListener());

            logger.debug("Executing ruleset...");
            kieSession.execute(CommandFactory.newBatchExecution(commands));

        } else if (properties.getKieSessionType() == KieSessionType.STATEFUL) {

            KieSession kieSession = kieContainer.newKieSession(properties.getKieSessionName());
            if (kieSession == null) {
                throw new IllegalArgumentException("Unknown KIE session: " + properties.getKieSessionName());
            }

            try {
                if (properties.isRuleTraceEnabled()) kieSession.addEventListener(ruleEngineTraceListener);
                if (properties.isRuleAgendaListenerEnabled()) kieSession.addEventListener(new RuleEngineAgendaListener());
                if (properties.isRuleWorkingMemoryListenerEnabled()) kieSession.addEventListener(new RuleEngineWorkingMemoryListener());
                if (properties.isProcessListenerEnabled()) kieSession.addEventListener(new ProcessEventListener());

                logger.debug("Executing ruleset...");
                kieSession.execute(CommandFactory.newBatchExecution(commands));
            } finally {
                // A completed process may already have disposed the session
                try { kieSession.dispose(); } catch (IllegalStateException alreadyDisposed) { logger.debug("Session already disposed."); }
            }
        } else {
            throw new Exception("Unsupported KIE Session type: " + properties.getKieSessionType());
        }

        // Mark completion time
        LocalDateTime completedOn = LocalDateTime.now();

        // Report
        ExecutionDuration duration = calculateExecutionDuration(startedOn, completedOn);
        logger.debug("Rule Execution started: " + startedOn + ", ended: " + completedOn + ", duration: " + duration + "...");

        // Prepare the execution results
        RuleResults results = new RuleResults();
        results.setStartedOn(formatLocalDateTime(startedOn));
        results.setCompletedOn(formatLocalDateTime(completedOn));
        results.setExecutionDuration(duration);

        // Add the list of rules that fired as well as the count
        results.setFiredRuleCount(ruleEngineTraceListener.getRulesFired().size());
        results.setRulesFired(ruleEngineTraceListener.getRulesFired());

        return results;
    }

    private KieContainer createKieContainer(final KieServices kieServices, final KieContainerType kieContainerType, final String releaseId) throws Exception {

        if (kieContainerType == KieContainerType.CLASSPATH) {

            logger.debug("Using classpath container...");
            return kieServices.getKieClasspathContainer();
        }

        if (kieContainerType == KieContainerType.RELEASE_ID) {

            if (releaseId == null || releaseId.split(":").length != 3) {
                throw new IllegalArgumentException("release.id must be groupId:artifactId:version, but was: " + releaseId);
            }

            logger.debug("Using releaseId container: " + releaseId);
            return RELEASE_ID_CONTAINERS.computeIfAbsent(releaseId, id -> {
                String[] gav = id.split(":");
                return kieServices.newKieContainer(kieServices.newReleaseId(gav[0], gav[1], gav[2]));
            });
        }

        throw new Exception("Unsupported KIE container type: " + kieContainerType);
    }

    private ExecutionDuration calculateExecutionDuration(LocalDateTime begin, LocalDateTime end) {

        ExecutionDuration ed = new ExecutionDuration();
        ed.setDays(ChronoUnit.DAYS.between(begin, end));
        ed.setHours(ChronoUnit.HOURS.between(begin, end));
        ed.setMinutes(ChronoUnit.MINUTES.between(begin, end));
        ed.setSeconds(ChronoUnit.SECONDS.between(begin, end));
        ed.setMilliseconds(ChronoUnit.MILLIS.between(begin, end));
        return ed;
   }

   private String formatLocalDateTime(LocalDateTime ldt) {

       DateTimeFormatter formatter = DateTimeFormatter.ofPattern(DATE_TIME_FORMAT);
       return ldt.format(formatter);
   }
}
