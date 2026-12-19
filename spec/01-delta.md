provenance: public-docs

# 01 — Edition delta and build order (docs-marker based)

Known-lossy: only items the docs mark Pro-only are separated. Sluice ships everything
unlocked, so the delta is a build-order hint, not a gating list. Pro markers (verbatim):
Scanner, Running scans (crawl/audit/live tasks/results/reporting), Collaborator, Agents,
Burp MCP, Engagement tools, Locator, Explain selected text, project files, search,
full Intruder (Community = demo), BApp Pro extensions.

## Build order (all unlocked)
1. Core: event bus, settings (done); message model (request/response/WebSocket frame, headers, body, h2 normalisation, streaming vs buffered) and persistence (SQLite, versioned) specced and built together
2. Traffic engine, built against the message model: listeners, TLS/CA, HTTP/1.1, HTTP/2, WebSocket, scope, match/replace, intercept
2b. Parity harness skeleton (Phase 4): replay corpus through Sluice and Community, diff
3. Manual tools: history/logger, site map, Repeater, Decoder, Comparer, Sequencer, Organizer, Locator, Inspector, engagement tools
4. Intruder (four attack types, pools, grep)
5. Scanner (per-issue gloss written first, then checks): crawler, passive, active, insertion points, config, queue, issues, reports
6. Collaborator (self-hosted), extensions, scriptlets, MCP
7. Packaging

## Phase 2 inputs
(a) docs inventory (01-feature-inventory, 01-docs-*), (b) Community UI walkthrough:
black-box, exhaustive inventory of every menu, tab, setting pane and dialog CE exposes,
recorded in spec/01-ce-walkthrough.md (provenance: behaviour), mapped 1:1 to module specs.
Everything CE exposes, Sluice must have; docs Pro markers add the Pro-only surface.

## Reconciliation GATE (Phase 2 does not exit until clean)
- Every inventory row and every walkthrough item has a module spec.
- Every module spec cites an inventory row or walkthrough item.
- Unmatched items are explicit entries in OPEN.md.
Status: NOT CLEAN (module specs not yet written; walkthrough not yet done).
