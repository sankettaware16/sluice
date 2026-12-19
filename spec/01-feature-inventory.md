provenance: public-docs

# 01 — Documented feature inventory (doc-derived)

Sources (fetched 2026-12-19):
- https://portswigger.net/burp/documentation/desktop/tools (sidebar tree; index page was truncated at ~39k of ~57k chars)
- https://portswigger.net/burp/pro/features (no per-feature edition markers)
- https://portswigger.net/burp/communitydownload ("What's included?" comparison, 13 items)

Edition legend: PRO = marked Pro-only verbatim; CE-LIM = limited in Community;
BOTH = stated in both; ? = docs do not state; PRO? = secondary summary says Pro, not verbatim.

## Edition facts stated by the docs
| Item | Edition |
|---|---|
| HTTP(s)/WebSockets proxy and history | BOTH |
| Repeater, Decoder, Sequencer, Comparer | BOTH |
| Intruder | CE-LIM (demo) / PRO full |
| Project files | PRO |
| Web vulnerability scanner | PRO |
| Crawl and content discovery | PRO |
| Search function | PRO |
| Collaborator / OAST | PRO |
| Agents | PRO |
| Explaining selected text (message editor) | PRO |
| Pro-exclusive BApp extensions | PRO |
| Reports ("Generating a report") | PRO |

Everything else: ?  (the docs do not say). This is the known gap in the edition delta.

## Tool inventory (docs base: .../desktop/tools/)
Dashboard · Burp's browser · Agents [PRO] > MCP server (PRO?) · Proxy (intercept,
HTTP history, WebSockets history, match & replace, CA certs, invisible proxying,
filters/scripts/custom columns) · Repeater (HTTP/WebSocket messages, tabs, tab
groups, send group, custom actions, tab settings) · Intruder (positions, 4 attack
types, payload types/lists, processing, resource pools, settings, results
analysis/filter/save, enumerate/fuzz/harvest) · Target (site map, scope, crawl
paths, issue definitions, manual mapping, unrequested items, attack surface
analysis, site-map comparison) · Inspector · Message editor (text editor, explain
[PRO]) · Collaborator [PRO] · Logger (entries, custom columns, task logger,
capture/view filters) · Sequencer (live capture, tests) · DOM Invader (DOM XSS,
web messages, prototype pollution, DOM clobbering, canary) · Clickbandit ·
Comparer · Decoder (incl. JWT) · Engagement tools (target analyzer, content
discovery, CSRF PoC generator, manual simulator) PRO? · Organizer · Locator PRO? ·
Scanner (separate docs tree; PRO?) · Command palette · Quick search · Search ·
Context menu · Filter settings.

Extending: Extensions (BApp store, manual install, management, Montoya
creation/debugging) · Bambdas (managing, importing, creating, custom actions) ·
Custom scan checks / BCheck-style definitions (managing, importing, writing, testing).

Features-page items not in the tools tree: HTTP/2 support, pretty-print
(JSON/JS/CSS/HTML/XML), authenticated scanning, OpenAPI/GraphQL/SOAP API scanning,
JS analysis engine, scan configurations, automated report generation, built-in
browser for SPA crawling.

## Tail of the tools index (now read)
Extending: Extensions (BApp store, Montoya creation/debugging, loading, BApp
acceptance, AI extensions, legacy Extender API), Bambdas, custom scan checks.
Running scans [Pro only]: web app scans (full crawl+audit, specific messages, configs,
scope, app logins, resource pools), API-only scans, custom/extension checks, live tasks,
results (summary, audit items, insertion points, issues, event log, audit log, live crawl
view), reporting. Burp AT (AI assistant; tasks, skills, tools, autonomy; out of scope
for Sluice v1, listed OPEN). Project files [create/manage]. Settings (see
01-docs-settings.md). Layout customization. Mobile (iOS/Android proxy setup).
HTTP/2 testing (basics, normalization in editor, h2-exclusive attacks).
Troubleshooting (launch options, Java options).
Tools-index Professional markers (verbatim): Agents, Burp MCP, Scanner, Collaborator,
Engagement tools, Locator. No tool entry carries a Community marker.
Scanner and settings detail: see 01-docs-scanner.md and 01-docs-settings.md.

## Gaps and open entries (do not drop)
- OPEN: per-sub-page edition markers for most tool sub-pages.
- OPEN: documented issue catalogue (kb table is JS-rendered; not in fetched text).
- OPEN: Burp AT (AI) tooling, scope decision pending.
- OPEN: scanner pages not fetched (error reference, api faq, login-form identification,
  recorded-login practice, bcheck worked examples).

## Mapping to build list (reconciled at Phase 2 exit)
Every section-7 module in prompt.md must map to a row above; unmapped ones become
explicit OPEN entries. Not yet done.
