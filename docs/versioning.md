# <img src="images/rules-ninja.svg" alt="Rules Ninja" height="56" align="absmiddle">&nbsp;Versioning

<p align="center">
  <a href="https://kie.apache.org/"><img src="images/kie.png" alt="KIE" height="44"></a>&nbsp;&nbsp;
  <a href="https://kie.apache.org/docs/components/drools/"><img src="images/drools-logo.svg" alt="Drools" height="44"></a>&nbsp;&nbsp;
  <a href="https://kogito.kie.org/"><img src="images/kogito-logo.svg" alt="Kogito" height="44"></a>
</p>

---

> Versions are `MAJOR.MINOR.PATCH`, and the file `VERSION` is the single source.

---
<sub>**01 · BEFORE THE FIRST PRODUCTION RELEASE**</sub>

## Before the first production release

The version is `0.MINOR.COMMIT`.

| Number | Changes when | How |
|---|---|---|
| First (`0`) | The first production release | Only by a deliberate `make release V=1.0.0` |
| Second | A change adds a new feature | `make minor` |
| Third | Every commit | The pre-commit hook adds one and stages the files that carry the version; it does nothing when the commit already changes `VERSION` |

Install the hook once per clone with `make hooks`. Do not edit versions by hand: `make version` writes `VERSION` into the POMs and the Markdown version markers, and `make check` (also run by `make install`) fails when any file disagrees.

---
<sub>**02 · AFTER 1.0.0**</sub>

## After 1.0.0

The usual rules: patch for fixes, minor for compatible features, major for breaking changes.
