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

## TO DO (this file continues)
Per-tab screens, context menus, settings panes, dialogs, on-disk files, proxy default
listener behaviour.
