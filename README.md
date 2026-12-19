# Sluice

An open-source (Apache-2.0) intercepting web proxy and security testing suite, in
development. Everything is unlocked; there is no license layer.

## Status
Early. Core (event bus, settings) exists; the proxy engine and tools are not built yet.
See JOURNAL.md for progress and OPEN.md for known gaps.

## How it is built
Spec-first reimplementation (not clean-room). Behaviour comes from public documentation,
RFCs, OWASP WSTG/CWE, the public extension API artifact, and black-box observation of the
Community Edition. Provenance of each spec is labelled at the top of the file
(public-docs, behaviour, archive-listing). The Community jar's resource index was read as
an archive listing for issue type IDs, names, severity and CWE only. No decompiled code is
used. Third-party full-edition binaries are not used as a source.

## Differences from the original
Own UI strings and layout, own extension API (dev.sluice.api), self-hosted Collaborator,
no AI assistant in 1.0, everything enabled by default.

## Build
`mvn test` (JDK 21, Maven 3.9+).
