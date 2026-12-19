provenance: behaviour

# 005 — REA analysis of Community Edition jar allowed

**Date:** 2026-12-19  
**Supersedes:** Partial override of 001 (jar analysis still prohibited for
the full-edition/cracked jar, loader.jar, keygen and launcher).

**Decision:** The user explicitly authorised using REA reverse-engineering
tools to analyse the Community Edition jar. This supplements public docs
and black-box observation as a source.

**Scope:**
- Community Edition jar may be opened with REA for structural analysis:
  class hierarchy, method signatures, control flow, resource layouts.
- Findings enter specs with `provenance: rea-analysis` (new label).
- The full-edition jar, loader.jar, the keygen and the launcher remain
  off-limits (decision 001 unchanged for those).
- Code is still written from specs, not copied from decompiled output.

**Rationale:** User request — REA provides accurate structural data that
accelerates understanding of the tool's internal architecture, scanner
check implementations, extension API behaviour, and UI layout without
relying on incomplete documentation.
