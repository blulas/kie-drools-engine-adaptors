# <img src="docs/images/rules-ninja.svg" alt="Rules Ninja" height="56" align="absmiddle">&nbsp;Rules Ninja Drools Rule Engine Adaptors

<p align="center">
  <a href="https://kie.apache.org/"><img src="docs/images/kie.png" alt="KIE" height="44"></a>&nbsp;&nbsp;
  <a href="https://kie.apache.org/docs/components/drools/"><img src="docs/images/drools-logo.svg" alt="Drools" height="44"></a>&nbsp;&nbsp;
  <a href="https://kogito.kie.org/"><img src="docs/images/kogito-logo.svg" alt="Kogito" height="44"></a>
</p>

---

> A small Java library that runs Apache KIE rules, decision models and stateless ruleflows embedded in any Java process, with one call and one properties file.

| | |
|---|---|
| **Type** | Library (jar) |
| **Runtime** | Embedded (plain Java 21), no container needed |
| **Apache KIE** | 10.2.0 (Drools, DMN, Kogito process engine) |
| **Version** | <!-- version -->0.1.1<!-- /version --> |
| **Coordinates** | `com.rulesninja.rules:rules-engine-adaptors` |
| **Base package** | `com.rulesninja.rules.engine.adaptors` |

---
<sub>**01 · WHAT IT DOES**</sub>

## What it does

The Drools and DMN APIs are powerful but verbose: containers, bases, sessions, commands, listeners, results. The adaptors wrap that into two classes.

| Adaptor | Runs | Result |
|---|---|---|
| `RuleEngineAdaptor` | DRL rules in a stateless or stateful KIE session, optionally driven by a **stateless BPMN ruleflow** | `RuleResults`: the facts, the rules that fired, timings |
| `DecisionModelAdaptor` | A DMN model, selected by namespace and name | `DecisionModelResults`: one `DecisionResult` per decision, evaluation messages, timings |

Everything about a rule set (which KIE base, which session, which listeners, which ruleflow) lives in `application.properties`, keyed by the rule set name, so the Java stays three lines long.

---
<sub>**02 · USE IT**</sub>

## Use it

```xml
<dependency>
  <groupId>com.rulesninja.rules</groupId>
  <artifactId>rules-engine-adaptors</artifactId>
  <version>0.1.0</version>
</dependency>
```

```java
public class BankingDepositRules extends RuleEngineAdaptor {
    public RuleResults process(Deposit deposit) throws Exception {
        return execute("banking-deposit-rules", Map.of(deposit.getId(), deposit));
    }
}
```

```properties
banking-deposit-rules.kie-base.name=banking-deposit-rules
banking-deposit-rules.kie-session.name=banking-deposit-rules-stateless
banking-deposit-rules.kie-session.type=STATELESS
banking-deposit-rules.enable.rule.trace=true
```

The facts are updated in place, so after `execute` the deposit object carries the rule outputs. For a DMN model, extend `DecisionModelAdaptor` and call `execute("core-banking", inputs)`.

---
<sub>**03 · CONFIGURATION**</sub>

## Configuration

Every key is prefixed with the rule set name (`<name>.`). Keys without a default are required.

| Point | Key | Default | Meaning |
|---|---|---|---|
| 🟡 C1 | `kie-base.name` | required | KIE base declared in `kmodule.xml` |
| 🟡 C2 | `kie-session.name` | required (rules) | KIE session declared in `kmodule.xml` |
| 🟡 C3 | `kie-session.type` | `STATELESS` | `STATELESS` or `STATEFUL` |
| 🟡 C4 | `kie-container.type` | `CLASSPATH` | `CLASSPATH`, or `RELEASE_ID` to load a kjar from Maven |
| 🟡 C5 | `release.id` | none | `groupId:artifactId:version`, used with `RELEASE_ID` |
| 🟡 C6 | `ruleflow.name` | none | BPMN process id to start; needs `STATEFUL` |
| 🟡 C7 | `enable.rule.trace` | `false` | Report the names of the rules that fired |
| 🟡 C8 | `enable.agenda.listener` / `enable.working-memory.listener` / `enable.process.listener` | `false` | Debug logging of engine events |
| 🟡 C9 | `dmn-model.name`, `dmn-model.namespace` | required (DMN) | The DMN model to evaluate |
| 🟡 C10 | `enable.listener` | `false` | Debug logging of DMN evaluation events |

> **Note**: a ruleflow needs a `STATEFUL` session. The process is still stateless: the adaptor creates the session, starts the process, and disposes the session when the process ends. A `StatelessKieSession` always fires all rules after the batch, which is too late once the process has ended the session, so the adaptor rejects that combination with a clear error.

---
<sub>**04 · DEPENDENCIES AND LOGGING**</sub>

## Dependencies and logging

Versions come from Maven bills of materials: `kogito-bom`, `drools-bom` and `kie-dmn-bom`, all at one KIE version. Drools 10 needs `drools-xml-support` on the classpath to read `kmodule.xml`; the adaptors declare it so consumers do not have to.

The library depends on **`slf4j-api` only**. A logging binding belongs to the application: slf4j-simple for a plain program, JBoss Log Manager on Quarkus, Logback on Spring Boot. See [Logging](docs/logging.md) for how the dependencies cascade.

---
<sub>**05 · BUILD AND VERSION**</sub>

## Build and version

```bash
make test        # unit tests: stateless and stateful DRL, ruleflow, DMN, error paths
make install     # install into ~/.m2
make hooks       # count commits in the third version digit
```

The version is `0.MINOR.COMMIT` until the first production release; see [Versioning](docs/versioning.md). Related Rules Ninja projects: the demos repository (`kie-drools-demos`) uses these adaptors in every embedded project, and the skills repository (`kie-drools-skills`) generates new projects that depend on them.
