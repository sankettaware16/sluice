provenance: behaviour

# 01 — Community Edition black-box walkthrough (v2026.3.3, Linux, virtual display :99)

Method: launched the downloaded jar under Xvfb, screenshots via `import`, driven by xdotool.
Own wording; no vendor strings are to be reused in Sluice. Items marked [locked] are shown
disabled in CE with a Pro-only note: Sluice ships them enabled.

## Startup flow
JRE-support warning (with "don't show again"), update-available dialog (phones home at
startup; Sluice must not), project dialog: temporary project only in CE (new disk project
and open project are locked), then a configuration choice (defaults / project settings /
config file; "default to the above in future"; "disable extensions"), then the main window.
Title shows edition, version and project name. Dashboard shows an upsell banner (Sluice: none).

## Main window
Menu bar: Burp, Project, Intruder, Repeater, View, Help. Top tabs (two-row wrap):
Dashboard, Target, Proxy, Intruder, Repeater, Collaborator, Sequencer, Decoder, Comparer,
Logger, Organizer, Extensions, Discover. Right of tabs: embedded-browser icon, command
palette icon, settings icon. Status bar: Event log, All issues, memory use meter, AI toggle.

### Dashboard
Tasks panel: New scan, New live task, pause/resume all, task settings, help; filter and
search; task cards (default task: live passive crawl from Proxy, all traffic; capturing
toggle). Task detail: Summary tab with items added to site map (host, method, URL, status,
MIME), task configuration, progress counters (site map items added, responses processed,
queued), task log.

## Menus
- Burp: Search [locked], Settings, Configuration library, User settings (submenu),
  Infiltrator [locked], Clickbandit, Collaborator client [locked], Exit.
- Project: Project settings, Rename, Save copy [locked], Import project file [locked].
- Intruder: Start attack, Open saved attack [locked], Send to Repeater, Save/Load attack
  config [locked, submenus], Copy attack config (submenu), New tab behavior (submenu),
  Automatic payload positions (submenu), Configure predefined payload lists [locked],
  Close attack results preferences.
- Repeater (all toggles): Update Content-Length (on), Unpack compressed responses (on),
  Follow redirections (submenu), Process cookies in redirections, Enforce protocol choice
  on cross-domain redirections, Normalize HTTP/1 line endings (on), Enable HTTP/1
  connection reuse, Enable HTTP/2 connection reuse (on), Strip Connection header over
  HTTP/2 (on), Allow HTTP/2 ALPN override, Streaming response timeout (submenu), Action (submenu).
- View: Restore default tab layout; show/hide each tool tab (Collaborator, Comparer,
  Dashboard, Decoder, Discover, Extensions, Intruder, Logger, Organizer, Proxy, Repeater,
  Sequencer, Target).
- Help: documentation, getting started, using the suite, support, release notes, report
  bug, diagnostics, browser health check, about, check for updates, clean-from-computer.

## Observed network behaviour
- Startup: update check to the vendor service. Sluice: no phone-home; update check opt-in only (decision pending).

## Tabs (observed)
- Target: sub-tabs Site map, Scope, Issues. Empty state offers learn-more and open-browser.
- Proxy: sub-tabs Intercept, HTTP history, WebSockets history, Match and replace, plus a
  Proxy settings link. Intercept toolbar: toggle intercept, Forward (with dropdown), Drop
  (with dropdown); open-browser button; help; overflow menu. Default state: intercept off.
- Intruder / Repeater: empty-state onboarding explaining "send a request here from anywhere"
  (right-click > Send to ...), with dismiss-forever option.
- Collaborator: locked in CE (upsell banner).
- Sequencer: sub-tabs Live capture, Manual load, Sequencer settings. Live capture: request
  list (Remove, Clear), Start live capture; token location (cookie, form field, custom
  location with Configure).
- Decoder: input area; Text/Hex toggle; Decode as..., Encode as..., Hash... dropdowns;
  Smart decode; help.
- Comparer: two item tables (select item 1, item 2) with Paste, Load, Remove, Clear;
  Compare Words / Bytes.
- Logger: capture-filter bar (memory limit 100MB; requests up to 1MB, responses up to 1MB),
  logging on/off toggle; empty state.
- Organizer: Collections side list with New and search; default collection Inbox.
- Extensions: sub-tabs Installed, BApp Store, APIs, Custom scan checks, Bambda library,
  Extensions settings. Installed: table (loaded, type, name, AI enabled, AI credits, system
  impact, auto-reload), Add/Remove/Up/Down; details/output/errors panes.
- Discover: onboarding content (set scope, map site, analyse surface, test) plus remote
  marketing content (a vendor-service fetch; Sluice ships local help only).
- Embedded-browser button and command-palette button in the tab bar; settings gear.

## Settings dialog
Search box; All / User / Project filter chips; expand/collapse all; "Manage global settings"
menu. Tree: Tools (Proxy, Intruder, Repeater, Sequencer, Comparer, Burp's browser), Project,
Sessions, Network, User interface, Suite, AI, Extensions; plus Configuration library link.
Proxy pane: listeners table (running, interface, invisible, redirect, certificate, TLS
protocols, HTTP/2 support) with Add/Edit/Remove; default listener 127.0.0.1:8080 with
per-host certificate; Import/export CA certificate and Regenerate CA certificate; request
interception rules table (enabled, operator, match type, relationship, condition) with
Add/Edit/Remove/Up/Down. Default request rules: file extension does not match
gif|jpg|png|css|js|ico... (enabled), request contains parameters (off), HTTP method does not
match get|post (off), URL is in target scope (off); options: auto-fix missing/superfluous
newlines (off), auto-update Content-Length (on); response interception rules (off) follow.

## Runtime and on-disk behaviour
- Listens on 127.0.0.1:8080 (proxy) and one extra loopback port on a random number.
- User data under ~/.BurpSuite: user and workspace config JSON (separate files per edition),
  ConfigLibrary, bambdas, bchecks, sessions (a per-process .run file), themes, updates,
  embedded-browser profile and extension folders, dom-invader and navigation-recorder dirs,
  plus tmp files in /tmp. Config is JSON.
- Sluice: own directory (~/.config/sluice, ~/.local/share/sluice), no vendor paths.

## Coverage status
Covered: startup flow, main window, six menus, every top tab's empty state and toolbar,
settings tree and Proxy pane. NOT covered (see OPEN.md): per-tab populated states, context
menus, remaining settings panes (docs spec 01-docs-settings.md covers their options), modal
dialogs (scan launcher, listener editor, rule editors).

Per-tab screens, context menus, settings panes, dialogs, on-disk files, proxy default
listener behaviour.
