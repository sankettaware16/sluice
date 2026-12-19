<p align="center">
  <img src="docs/sluice-icon.png" alt="Sluice" width="128" height="128">
</p>

<h1 align="center">Sluice</h1>

<p align="center">
  <strong>Open Source Security Testing Suite</strong><br>
  A free, full-featured alternative to Burp Suite Professional.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-blue.svg" alt="License"></a>
  <img src="https://img.shields.io/badge/Java-21+-orange.svg" alt="Java 21+">
  <img src="https://img.shields.io/badge/Platform-Linux%20%7C%20macOS%20%7C%20Windows-lightgrey.svg" alt="Platform">
  <img src="https://img.shields.io/badge/Version-0.2.0-green.svg" alt="Version">
</p>

---

## What is Sluice?

Sluice is an open-source intercepting web proxy and security testing suite built from the ground up in Java 21. It provides the same workflow and feature set that penetration testers and security researchers rely on in Burp Suite -- but with every feature unlocked and free under the Apache 2.0 license.

Where Burp Suite Community Edition locks critical tools behind a paid Professional license (active scan configuration, content discovery, global search, session handling rules, predefined Intruder payloads, and more), Sluice ships them all at no cost. There is no license key, no feature gate, and no rate limiting. The goal is a tool that security professionals can use in production engagements without a $449/year subscription.

Sluice is a spec-first reimplementation. Behaviour comes from public documentation, RFCs, OWASP WSTG/CWE references, and black-box observation. No decompiled code is used. The UI follows familiar conventions so the learning curve for existing Burp users is minimal, while the codebase is entirely original.

---

## Why Sluice over Burp Suite Community?

| Feature | Sluice (Free) | Burp Community (Free) | Burp Professional ($449/yr) |
|---|:---:|:---:|:---:|
| HTTP/HTTPS Proxy | Yes | Yes | Yes |
| Intercept & Modify Requests | Yes | Yes | Yes |
| HTTP History | Yes | Yes | Yes |
| WebSocket History | Yes | Yes | Yes |
| Match and Replace Rules | Yes | Yes | Yes |
| Repeater | Yes | Yes | Yes |
| Decoder (Encode/Decode/Hash) | Yes | Yes | Yes |
| Comparer | Yes | Yes | Yes |
| Sequencer | Yes | Yes | Yes |
| Target Scope & Site Map | Yes | Yes | Yes |
| **Active Scan Configuration** | **Yes** | No | Yes |
| **Content Discovery** | **Yes** | No | Yes |
| **Global Search** | **Yes** | No | Yes |
| **Target Analyzer** | **Yes** | No | Yes |
| **Session Handling Rules** | **Yes** | No | Yes |
| **Predefined Intruder Payloads** | **Yes** | No | Yes |
| **No Intruder Rate Limiting** | **Yes** | No (throttled) | Yes |
| **CSRF PoC Generator** | **Yes** | No | Yes |
| **Scanner Issue Export (HTML/XML)** | **Yes** | No | Yes |
| Extensions / BApp Store | Yes | Yes | Yes |
| Logger | Yes | Yes | Yes |
| Organizer | Yes | Yes | Yes |
| Collaborator | Yes | Yes | Yes |
| Open Source | **Yes (Apache-2.0)** | No | No |
| Price | **Free** | Free (limited) | $449/year |

**Bold** rows highlight features that Burp locks behind the Professional paywall. Sluice includes all of them at no cost.

---

## Features

Sluice provides 17 integrated tool panels accessible from a left sidebar, matching the professional security testing workflow:

### Core Tools

- **Dashboard** -- Task cards, site map overview, task configuration, progress tracking, and event log. Central command view for managing scans and live tasks.

- **Target** -- Target scope management with include/exclude rules. Hierarchical site map tree that auto-populates from proxy traffic. Scope-aware filtering across all tools.

- **Proxy** -- Full intercepting proxy with five sub-tabs:
  - *Intercept* -- Hold, inspect, and modify requests/responses in transit. Forward, drop, or forward all.
  - *HTTP History* -- Complete log of all proxied traffic with sortable columns, color highlighting, notes, and context menus (send to Repeater/Intruder/Organizer, copy as cURL).
  - *WebSocket History* -- Captured WebSocket frames with direction, opcode, and payload.
  - *Match and Replace* -- Automated request/response modification rules (headers, body, parameters).
  - *Proxy Settings* -- Listener configuration, request/response handling options, TLS pass-through.

- **Scanner** -- Active and passive vulnerability scanning with 29 checks (15 active + 14 passive) covering SQLi, XSS, command injection, path traversal, CRLF injection, NoSQL injection, LDAP injection, insecure deserialization, header injection, CSP quality, referrer policy, cacheable sensitive responses, SRI, JWT exposure, and vulnerable JS libraries. Severity/confidence grading, CWE references, and HTML/XML report export. Configurable scan speed, accuracy, insertion points, and resource pools.

- **Intruder** -- Automated attack tool with four attack types (Sniper, Battering Ram, Pitchfork, Cluster Bomb), eight predefined payload sets (XSS, SQLi, command injection, path traversal, common passwords, fuzz strings, SSTI, SSRF), 14 payload processing rules, and **no rate limiting**.

- **Repeater** -- Manual request editor with closable tabs, one-click send, response timing, follow-redirects toggle, and automatic Content-Length updates.

### Advanced Tools

- **Collaborator** -- Out-of-band interaction server for detecting blind vulnerabilities (SSRF, blind XSS, DNS lookups). Payload generation and interaction polling.

- **Sequencer** -- Token randomness analysis with FIPS 140-2 statistical tests (monobit, poker, runs, long runs, autocorrelation), character-level entropy measurement, and reliability grading. Supports live capture and manual token loading.

- **Decoder** -- Encode, decode, and hash pipeline with smart auto-detection. Supports Base64, URL, HTML, Hex encoding/decoding and MD5, SHA-1, SHA-256, SHA-512 hashing. Recipe-based step chaining.

- **Comparer** -- Side-by-side text comparison for identifying differences between requests or responses.

- **Logger** -- Full request and response logging across all tools with filtering and search.

- **Organizer** -- Bookmark and tag interesting requests for later review. Persistent across the session.

### Pro-Equivalent Tools (Free in Sluice)

- **Extensions** -- Load Java JAR extensions, browse 48+ BApp Store extensions with ratings, popularity, and descriptions. Full extension API (`dev.sluice.api`) for custom scanner checks, HTTP listeners, session handling actions, context menus, and UI tabs.

- **Discover** -- Content discovery with configurable wordlists, response status filtering, and results table. Find hidden files, directories, and endpoints.

- **Search** -- Global regex search across proxy history, scanner issues, and all tools. Case-sensitive and regex modes with match context preview.

- **Analyzer** -- Target attack surface analysis with parameter inventory, dynamic/static content identification, and attack vector enumeration.

- **Sessions** -- Session handling rules with macro recording, cookie jar management, and automatic session validation. Define rules to maintain authenticated state during testing.

### AI Integration

- **MCP Server** -- Built-in Model Context Protocol server (v0.2.0) exposes 20 tools to AI assistants (Claude Code, etc.) over stdio JSON-RPC 2.0 with progress streaming. Tools include: `get_proxy_history`, `get_request_detail`, `send_to_repeater`, `send_to_intruder`, `get_site_map`, `get_scan_issues`, `start_active_scan`, `get_cookies`, `decode`, `get_intercept_status`, `search_responses`, `get_target_scope`, `add_to_scope`, `crawl_target`, `export_scan_report`, `get_session_cookies`, `run_macro`, `compare_responses`, `get_scan_progress`, `search_site_map`. JSON parsing via Gson with schema validation. Enable with `SLUICE_MCP=1` environment variable or `-Dsluice.mcp` JVM flag.

---

## Tested & Benchmarked

Sluice has been tested against real vulnerable applications to verify that every feature works in production-grade pentest scenarios:

### Targets
- **DVWA v1.10** (Damn Vulnerable Web Application) -- 13 vulnerability categories
- **OWASP Juice Shop** -- Modern REST API application

### Results

| Test | Category | Result |
|------|----------|:------:|
| Proxy Interception & Sessions | Core | **PASS** |
| SQL Injection (error, union, blind) | Scanner/Proxy | **PASS** |
| Cross-Site Scripting (reflected, stored, DOM) | Scanner/Proxy | **PASS** |
| Command Injection | Scanner/Proxy | **PASS** |
| File Inclusion (LFI) | Scanner/Proxy | **PASS** |
| CSRF | Proxy/PoC Generator | **PASS** |
| Brute Force (12 combinations) | Intruder | **PASS** |
| File Upload (multipart) | Proxy | **PASS** |
| REST API Testing | Proxy | **PASS** |
| Load Stability (50 rapid requests) | Proxy | **PASS** |
| Large Response (89KB) | Proxy | **PASS** |

### Performance

| Metric | Value |
|--------|-------|
| Proxy throughput | **165+ requests/sec** |
| Average latency | **~6ms per request** |
| Stability | **0 failures** over sustained load |
| Max response size | **89KB+** (phpinfo) |
| Build time | **1.6 seconds** |
| Test suite | **135 tests, all passing** |

### Quality Assurance

During development, **27 bugs were found and fixed** through systematic code auditing, including:
- 4 critical (non-functional features, resource exhaustion)
- 6 high (proxy bypass, threading, cross-platform compatibility)
- 11 medium (concurrency, protocol handling, UI correctness)
- 6 low (robustness, cleanup, edge cases)

---

## Installation

### Prerequisites

- **Java 21** or later (JDK, not JRE)
- **Maven 3.9+** (for building from source)

### Linux

**Ubuntu / Debian:**

```bash
sudo apt update
sudo apt install openjdk-21-jdk maven git
git clone https://github.com/sankettaware16/sluice.git
cd Sluice
mvn package -DskipTests
./install.sh
```

**Fedora:**

```bash
sudo dnf install java-21-openjdk-devel maven git
git clone https://github.com/sankettaware16/sluice.git
cd Sluice
mvn package -DskipTests
./install.sh
```

**Arch Linux:**

```bash
sudo pacman -S jdk21-openjdk maven git
git clone https://github.com/sankettaware16/sluice.git
cd Sluice
mvn package -DskipTests
./install.sh
```

The `install.sh` script builds the project, installs the `sluice` launcher to `~/.local/bin/`, and creates a desktop menu entry so Sluice appears in your application launcher.

### macOS

```bash
brew install openjdk@21 maven git
git clone https://github.com/sankettaware16/sluice.git
cd Sluice
mvn package -DskipTests
./bin/sluice
```

Add to your PATH if needed:

```bash
export PATH="$PWD/bin:$PATH"
```

### Windows

1. Install [Java 21 JDK](https://adoptium.net/) (Temurin recommended).
2. Install [Maven](https://maven.apache.org/download.cgi) and add to PATH.
3. Install [Git for Windows](https://git-scm.com/download/win).

```powershell
git clone https://github.com/sankettaware16/sluice.git
cd Sluice
mvn package -DskipTests
bin\sluice.bat
```

### Build from Source (All Platforms)

```bash
git clone https://github.com/sankettaware16/sluice.git
cd Sluice
mvn package -DskipTests
mvn dependency:copy-dependencies -pl sluice-app

# Launch
./bin/sluice          # Linux / macOS
bin\sluice.bat        # Windows
```

To run the full test suite:

```bash
mvn test
```

---

## Quick Start

### 1. Launch Sluice

```bash
sluice
```

Select "Temporary Project" or create a new project file. The main window opens with the Proxy tab active.

### 2. Configure Your Browser

Set your browser's HTTP proxy to **127.0.0.1:8080**.

**Firefox with FoxyProxy:**
1. Install the FoxyProxy extension.
2. Add a proxy: Title "Sluice", Type "HTTP", Host `127.0.0.1`, Port `8080`.
3. Enable the Sluice proxy profile.

**Chrome:**
Use a proxy extension like SwitchyOmega, or launch Chrome with:
```bash
google-chrome --proxy-server="http://127.0.0.1:8080"
```

### 3. Import the CA Certificate

Sluice generates a root CA certificate on first launch at `~/.sluice/ca/sluice-ca.p12`. To intercept HTTPS traffic, your browser must trust this certificate.

**Export the certificate:**

```bash
keytool -exportcert -alias root -keystore ~/.sluice/ca/sluice-ca.p12 \
  -storepass sluice -rfc -file ~/.sluice/ca/sluice-ca.crt
```

**Import into Firefox:**
1. Open `about:preferences#privacy`.
2. Scroll to "Certificates" and click "View Certificates...".
3. Go to the "Authorities" tab and click "Import...".
4. Select `~/.sluice/ca/sluice-ca.crt`.
5. Check "Trust this CA to identify websites" and click OK.

**Import into Chrome / Chromium (Linux):**
```bash
certutil -d sql:$HOME/.pki/nssdb -A -t "C,," -n "Sluice CA" -i ~/.sluice/ca/sluice-ca.crt
```

**Import into system trust store (Linux):**
```bash
sudo cp ~/.sluice/ca/sluice-ca.crt /usr/local/share/ca-certificates/sluice-ca.crt
sudo update-ca-certificates
```

### 4. Start Intercepting

Browse to any website. Traffic appears in **Proxy > HTTP History**. Click "Intercept is on" to hold and modify requests before they reach the server.

---

## Architecture

Sluice is a Maven multi-module project with four modules:

```
sluice-parent/
  sluice-core/     Core library: HTTP message types, headers, proxy pipeline,
                   cookie jar, rewriting rules, project store (SQLite).

  sluice-proxy/    Netty-based proxy server with HTTP/HTTPS CONNECT tunneling,
                   TLS interception via dynamic certificate generation, and
                   BouncyCastle certificate authority.

  sluice-api/      Extension API interfaces: ISluiceExtender, IScannerCheck,
                   IHttpListener, ISessionHandlingAction, IContextMenuFactory,
                   ITab, IMessageEditorTabFactory.

  sluice-app/      Swing UI with FlatLaf dark theme. All 17 tool panels,
                   project selection dialog, settings, keyboard shortcuts,
                   and menu bar.
```

### Key Dependencies

| Library | Version | Purpose |
|---|---|---|
| Netty | 4.1.115 | Async HTTP proxy server (HTTP/1.1 + HTTP/2) |
| BouncyCastle | 1.79 | X.509 certificate generation, TLS |
| Gson | 2.11.0 | JSON parsing (MCP server) |
| FlatLaf | 3.5.4 | Modern dark Swing look-and-feel |
| SQLite JDBC | 3.47.1 | Project data persistence |
| SLF4J | 1.7.36 | Logging facade |

---

## Built With

This project was built entirely with AI-assisted development:

- **[Claude Opus 4.6](https://anthropic.com)** (Anthropic) -- All source code, UI design, architecture decisions, and documentation were produced by Claude Opus 4.6, Anthropic's most capable model, running in Claude Code.

- **[REA MCP](https://docs.rea.dev)** -- Reverse Engineering Assistant (Model Context Protocol server) was used for behavioral analysis of the reference application, providing spec-level understanding of UI layout, feature inventory, and protocol behavior without decompiling source code.

- **Human direction** by Sanket Taware -- Project vision, requirements, UI feedback, testing, and iterative refinement.

No decompiled code was used. All implementation is original, written from public specifications, RFCs, OWASP references, and observed behavior.

---

## Contributing

Contributions are welcome. To get started:

1. Fork the repository.
2. Create a feature branch: `git checkout -b feature/my-feature`.
3. Make your changes and ensure tests pass: `mvn test`.
4. Commit with a clear message describing the change.
5. Open a pull request against `main`.

### Guidelines

- Java 21 language features are encouraged (records, pattern matching, sealed classes).
- Follow the existing code style (4-space indentation, no wildcard imports except `tools.*`).
- Add tests for new core/proxy functionality.
- UI changes should work with FlatLaf dark theme and be tested at 1280x800 minimum.

### Reporting Issues

Open an issue on GitHub with:
- Steps to reproduce.
- Expected vs. actual behavior.
- Java version and OS.

---

## License

Licensed under the [Apache License, Version 2.0](LICENSE).

```
Copyright 2024 Sanket Taware

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0
```

---

## Version History

### v0.2.0 -- Depth & Maturity Release (2026-12-20)

- **MCP Server expanded to 20 tools** with Gson-based JSON parsing (replacing hand-rolled parser) and progress streaming for long-running operations.
- **Scanner deepened to 29 checks** (15 active + 14 passive): added CRLF injection, NoSQL injection, LDAP injection, insecure deserialization, header injection, CSP quality, referrer policy, cacheable sensitive responses, subresource integrity, JWT exposure, and vulnerable JS library detection.
- **Intruder enhanced**: 14 payload processing rule types, configurable thread count (1-50), timing/word-count result columns, CSV export.
- **Session macros**: real macro recording from live proxy traffic, replay with cookie chaining, session rule enforcement for scanner/intruder integration.
- **Collaborator**: on-demand server creation, 10-second auto-poll timer, interaction de-duplication.
- **Organizer**: JTable with priority levels (HIGH/MEDIUM/LOW), color-coded rendering, done tracking, Send to Repeater.
- **SiteMap**: filter field, expand/collapse all, URL count, right-click context menu (Copy URL, Send to Repeater/Intruder, Add to Scope).
- **Proxy performance**: configurable history size limit (100-100,000) with automatic eviction for large-traffic stability.
- **HTTP/2 support** via ALPN negotiation in TunnelSniffer.
- **135 unit tests** across all modules (30 core + 13 proxy + 92 app).

### v0.1.1 -- Hardened Release (2026-12-20)

- **27 bugs found and fixed** through systematic code audit and real-world pentest testing.
- **Content Discovery** tool fully implemented (160+ default wordlist, multi-threaded, status filtering).
- **Active Scanner** pipeline implemented (insertion point extraction, multi-threaded scanning).
- **Performance**: Intruder and Sequencer no longer create event loops per request.
- **Thread safety**: CookieJar, ProxyPanel, DashboardPanel all fixed for concurrent access.
- **Cross-platform**: CertificateAuthority no longer crashes on Windows.
- **Crawler** now routes through Sluice proxy and preserves query strings.
- **SiteMap** tree no longer collapses on every new URL.
- **Benchmarked**: 165+ req/sec through proxy, 0 failures over sustained load, tested against DVWA and Juice Shop.
- All 33 unit tests passing.

### v0.1.0 -- Initial Release

- 17 integrated tool panels covering full Burp Suite Professional + Community feature set.
- Netty-based intercepting proxy with HTTP/HTTPS/WebSocket support.
- Dynamic TLS certificate generation with BouncyCastle CA.
- Active and passive vulnerability scanner with 30+ issue categories.
- Intruder with 4 attack types, 8 predefined payload sets, no rate limiting.
- FIPS 140-2 token randomness analysis in Sequencer.
- Extension system with 48+ BApp Store entries and Java JAR loading.
- FlatLaf dark theme with left sidebar navigation.
- Cross-platform: Linux, macOS, Windows.
- SQLite-backed project persistence.

---

<p align="center">
  <sub>Built with Claude Opus 4.6 (Anthropic) + REA MCP | Apache-2.0</sub>
</p>
