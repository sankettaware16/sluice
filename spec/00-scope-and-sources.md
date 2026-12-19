provenance: public-docs

# 00 — Scope and sources

Project: Sluice (`dev.sluice`), Apache-2.0, no license layer.
Approach: spec-first reimplementation from public sources and black-box behaviour.

## Provenance scheme

Every spec file starts with one line: `provenance: public-docs | behaviour`.

- `public-docs`: vendor documentation, RFCs, OWASP WSTG, the published Montoya API
  (open-source Javadoc and the `montoya-api` artifact on Maven Central).
- `behaviour`: observed black-box behaviour of the Community Edition, whose
  Addendum D grants the right to analyse the behaviour of the documented
  functionality. Also observed behaviour of Apache-2.0 tools (ZAP, mitmproxy)
  used as design references only.

Each module spec cites at least one public source.

## Sources NOT used

- The full-featured edition jar, `loader.jar`, the keygen/loader, and the
  launcher script for it. No decompilation or analysis of them.
- Nothing decompiled enters specs or code.

## Toolchain (verified 2026-12-19)

- JDK: OpenJDK 21.0.13.1 — OK
- Node: v20.20.2 — OK
- Maven: 3.10.3 at ~/opt/maven — OK
- OS: Linux x86_64 (Ubuntu 24.04)

## Provenance enum (values: public-docs, behaviour, archive-listing, rea-analysis, decompiled[reserved, unused])

Open-ended. `decompiled` is reserved in the schema and currently unused, so a
later backfill needs no migration. Labels are a rewrite backlog, not a defence.

## Extension API: signatures vs semantics

The public `montoya-api` artifact gives signatures only. Call order, threading,
extension lifecycle and error behaviour come from the docs and black-box
observation. The artifact alone is not sufficient.

Target: `burp.api.montoya`-compatible surface is NOT reproduced by package name.
Sluice exposes its own `dev.sluice.api` and an adapter module may be added later,
compiled against the public Montoya artifact.

## Open items

- (done) Maven installed.
- Decide adapter strategy for the public extension API (Phase 8).

## Archive listing (Community jar only)
`archive-listing` = file names and plain-text resource metadata read from the
Community jar with unzip. Used for the issue type index (spec/01-issue-catalogue.md).
Only factual metadata is kept (ids, names, severity, CWE); vendor prose is not copied.
The cracked full-edition jar is not opened, listed or diffed (see decisions/001).
