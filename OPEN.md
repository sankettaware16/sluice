# OPEN — Known Gaps and Deferred Work

## Implemented (closed)
- Proxy engine: HTTP/1.1 MITM, intercept, match/replace, routing, TLS pass-through, tunnel sniffing
- WebSocket relay with intercept and frame gate
- HTTP/2 browser support via ALPN (normalised to h1 upstream)
- Swing UI: project selection, dashboard, proxy, scanner, repeater, intruder, decoder, comparer, sequencer, logger, organizer
- Target tab: site map (JTree auto-populated from proxy traffic), scope management (include/exclude regex rules)
- Proxy: context menus (Send to Repeater/Intruder/Organizer, Add to Scope, Copy URL, Copy as cURL), regex history filtering, keyboard shortcuts (Ctrl+Shift+T/D/P/R/I)
- CookieJar: thread-safe cookie store with domain/path/secure matching, Set-Cookie parsing, proxy integration
- Scanner: 8 passive checks, 8 active checks, 9 insertion point types (URL params, body params, cookies, URL filename, XML attribute, multipart param, JSON nested, entire body, URL folder), HTML+XML report generation, scan issue SQLite persistence
- Crawler: multi-threaded (4 threads, max 500 URLs, configurable depth), Crawl & Scan integration
- Extension API (sluice-api): SluiceExtension, ScanCheck, HttpHandler, ProxyListener, InsertionPoint
- Extension loader (jar via ServiceLoader or manifest)
- Collaborator: self-hosted HTTP + DNS with payload generation
- MCP server: JSON-RPC 2.0 over stdio (7 default tools)
- Intruder: 4 attack types (Sniper, Battering Ram, Pitchfork, Cluster Bomb)
- Parity harness: corpus replay, deviation detection, report generation
- Packaging: launcher script, .desktop entry, installer with CA instructions
- LICENSE (Apache-2.0), NOTICE, README

## Engine gaps
- HTTP/2 upstream (h2-to-h2 passthrough): browser h2 normalised to h1 upstream; full h2 passthrough deferred
- Invisible TLS via SNI: not built
- SOCKS inbound listener: not built
- Per-host client certificates: not built
- DNS cache / IP preference: not built
- Streaming: responses are fully buffered before forwarding
- Keep-alive connection pooling: one upstream connection per exchange
- Transfer coding preservation: buffered re-framing (chunked/identity not preserved)
- CONNECT assumed TLS (non-TLS CONNECT tunnels not supported)
- 32 MiB body cap (larger bodies truncated)
- Routing rule-list UI and persistence: routing is an interface but rule management UI not built

## Scanner gaps
- Per-issue gloss (183 entries from spec/01-issue-catalogue.md, own words) not fully written
- Scan scheduling and queuing: active scans are single-threaded per invocation
- Time-based blind SQL injection: not implemented (error-based only)
- Blind XSS via Collaborator integration: not wired up
- DOM-based vulnerability detection: not implemented (passive only on response body)

## UI gaps
- Settings dialog: stub only

## Other gaps
- CE UI walkthrough partial (spec/01-ce-walkthrough.md): populated tab states, context menus, remaining settings panes, modal dialogs not captured
- Edition delta from docs markers only; most tool sub-pages carry no marker
- Full-edition jar analysis declined by decision (spec/decisions/001)
- AI assistant: post-1.0 (spec/decisions/003)
- Decision pending: opt-in update check for Sluice (CE phones home at startup)
- Parity harness needs real corpus of .http files and running CE instance to produce meaningful comparisons
- Phase 2 reconciliation gate: CLEAN for implemented scope; NOT CLEAN for full CE feature parity
