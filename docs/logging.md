# <img src="images/rules-ninja.svg" alt="Rules Ninja" height="56" align="absmiddle">&nbsp;Logging

<p align="center">
  <a href="https://kie.apache.org/"><img src="images/kie.png" alt="KIE" height="44"></a>&nbsp;&nbsp;
  <a href="https://kie.apache.org/docs/components/drools/"><img src="images/drools-logo.svg" alt="Drools" height="44"></a>&nbsp;&nbsp;
  <a href="https://kogito.kie.org/"><img src="images/kogito-logo.svg" alt="Kogito" height="44"></a>
</p>

---

> One rule keeps logging working everywhere: a library brings the API, the application brings the implementation.

---
<sub>**01 · THE RULE**</sub>

## The rule

The adaptors, and every Rules Ninja library or generated project, depend on **`slf4j-api`** and nothing else for logging. Drools, DMN and Kogito log through SLF4J or JBoss Logging, and both reach the same place when the application supplies exactly one binding.

| Runtime | Binding supplied by | What to check |
|---|---|---|
| Plain Java and tests | `slf4j-simple` in **test** scope (or your own choice) | `mvn dependency:tree` shows one binding |
| Kogito on Quarkus | Quarkus (JBoss Log Manager, via its SLF4J bridge) | No logback or slf4j-simple on the runtime classpath |
| Kogito on Spring Boot | Spring Boot (Logback, via `spring-boot-starter-logging`) | Exactly one SLF4J provider at startup |

---
<sub>**02 · WHAT THE ADAPTORS BRING**</sub>

## What the adaptors bring

Resolved at runtime scope, the adaptors add only these logging artifacts:

| Artifact | Why it is there |
|---|---|
| `org.slf4j:slf4j-api` | The API the adaptors log through |
| `org.slf4j:jcl-over-slf4j` | Routes Commons Logging calls from third-party libraries into SLF4J |
| `org.jboss.logging:jboss-logging` | Used by KIE; it delegates to SLF4J when present |

None of these is a binding, so none can conflict with an application's choice.

> **Warning**: if the build prints "multiple SLF4J providers" or logs vanish, run `mvn dependency:tree | grep -iE "slf4j|logback|log4j"` and remove the extra binding. Exclude it where it enters, never by deleting the API.
