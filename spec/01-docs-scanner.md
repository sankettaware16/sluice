provenance: public-docs

# 01 — Scanner behaviour as documented

Sources: portswigger.net/burp/documentation/scanner/{crawling,auditing,scan-configurations/*,
browser-powered-scanning,scanning-spas,authenticated-scanning/*,api-scanning-reqs,bchecks/*},
/desktop/running-scans/{results/issues,reporting/report-settings,live-tasks}.
Sourcing caveat: report-settings, live-tasks and part of issues were read via
truncated-page summaries; labels may differ slightly from the live UI.

## Pipeline
Crawl (browser-powered by default; location identity by content, not URL) and Audit,
runnable in parallel. Audit phases: passive (no extra requests), active
(light / medium / intrusive), JavaScript analysis (static AST taint + dynamic headless
browser; static-only findings get lower confidence). Queue priority 80% attack-surface
exposure / 20% interest. Session kept by re-walking path with checkpoint rollback.
Error escalation: check -> insertion point -> request -> scan (pause or abort).

## Crawl settings
Max crawl depth; strategy (Faster, Fastest, More complete, Most complete, default);
limits (time, unique locations, requests); network timeouts; repeated-timeout handling;
login: authenticated-only, self-register, invalid-username probing; API crawling
(API definitions, WSDL, GraphQL introspection, common GraphQL endpoints); browser
(use browser, user-agent, out-of-scope resource fetch, read timeout); discovery
(submit forms, robots, sitemap, hidden links in comments/JS, pointer-clickable,
fragment routing).

## Audit settings
Speed (Fast/Normal/Thorough); accuracy (min false neg / normal / min false pos);
skip unlikely checks; maintain session; follow redirects; parallel crawl+audit;
total time; issue-noise reduction; timeouts. Scan types: Passive, Light active,
Medium active, Intrusive active, JavaScript analysis; per-check toggles.
Insertion points: URL param, body param (form/multipart/XML/JSON), cookie, param name,
headers, entire body, URL filename, URL folders; ignore rules (literal/regex);
frequent-point lightweight mode; nested (e.g. Base64 wrapping JSON); limits;
payload relocation (URL<->body<->cookie).

## Presets / built-ins
Lightweight (15 min cap), Fast, Balanced, Deep, CICD-optimized; 26 named built-in
configs (audit-check subsets, coverage, crawl limits 10/30/60 min @1500 locations,
crawl strategy, accuracy, never-stop-on-errors).

## Authenticated scanning
One method per scan: credentials (single-step) or recorded login sequence (SSO,
multi-step, TOTP, WebAuthn; recorded via browser extension). Unauthenticated phase
first, then per-account authenticated crawl.

## API scanning
OpenAPI (JSON/YAML, no external refs), SOAP WSDL, Postman v2.1.0 (collection vars
only), GraphQL (introspection or uploaded schema).

## Issues / reporting / live tasks
Severity: High, Medium, Low, Information. Confidence: Certain, Firm, Tentative.
Table: time, source, type, host, path, insertion point, severity, confidence, comment.
Report: HTML + XML (optional base64 messages); include background/remediation/detail/
CWE classifications; messages none/extract/full; group by type/severity/URL.
Live tasks: live audit, live passive crawl; tool scope, URL scope, dedupe;
resource pool for audit only.

## Declarative custom checks (BCheck-style) language
Metadata (language, name, description, author, tags); `run for each`, `define`,
exactly one `given ... then` (response/request/host/path/insertion-point variants);
if/else; conditions matches/differs from/in/is + OAST interactions; actions
send request (append/replace/remove), send request raw, send payload, report issue
(+continue); report fields name/severity/confidence/remediation/detail; reserved
request/response variables; functions (random_str, regex_replace, case, base64,
sha1/sha256/md5, collaborator address). Sluice will define its OWN DSL syntax with
equivalent expressive power (own keywords).

## OPEN
- Full issue catalogue: kb issue table is JS-rendered, not in fetched text. Build from
  WSTG/CWE directly unless archive-listing of installed product yields metadata.
- Not fetched: scanner error reference, api-scanning-faq, identifying-login-forms,
  recorded-login best practice/troubleshooting, bchecks worked examples.
- Confidence/severity semantics beyond names.
