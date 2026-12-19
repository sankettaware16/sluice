provenance: public-docs

# 01 — Settings surface as documented

Source: portswigger.net/burp/documentation/desktop/settings/** (all sub-pages read
2026-12-19). Option lists came through page summaries; verify labels before quoting.
Scope model: every setting is Project (saved in project) or User (global); some can be
overridden per project; JSON export/import globally or per setting; config library.

## Tools
- Proxy (project): listeners (port 8080 default, bind address, redirect, force TLS,
  invisible, cert mode self-signed/CA per-host/CA named host/PKCS#12, TLS protocols,
  HTTP/2 on listener); intercept rules (AND/OR, match type/relationship/regex),
  auto Content-Length, newline fix; WebSocket intercept (c->s, s->c, in-scope only);
  response modification (unhide fields, enable disabled, remove length limits, remove
  JS validation, remove JS, remove objects, https->http, strip cookie secure);
  match/replace; TLS pass-through list; history display (original/edited/auto-modified),
  out-of-scope logging, default intercept state (user); misc (HTTP/1.0 to server/client,
  keep-alive, Connection: close, strip Proxy-*, strip Accept-Encoding, strip
  Sec-WebSocket-Extensions, unpack gzip/deflate/brotli, disable web interface, suppress
  errors, don't log to history).
- Intruder (user): side panel, payload placement, new-tab config, close behaviour,
  payload list location.
- Repeater: connection reuse (HTTP/1, HTTP/2), ALPN override, update Content-Length,
  unpack compressed, normalize line endings, strip Connection over h2, follow redirects
  (never/on-site/in-scope/always), cookies in redirects, streaming timeout 600s,
  default tab group, tab view.
- Comparer: sync scrolling. Browser: store data, no-sandbox, GPU.

## Project
Scope (drop out-of-scope requests); Collaborator server (default public / none / private
with server+polling location, HTTP polling, health check); Tasks (resource pools:
max concurrent, delay fixed/random/incremental, auto-throttle on 429/503/custom;
auto-start; scheduled pause/resume); automatic backup; per-tool logging.

## Sessions
Session handling rules (scope: tools, URLs, params; actions: cookie jar, set cookie/param,
check session valid, in-browser recovery, run macro, post-request macro, extension action,
set header, replace match, apply authentication [bearer/basic/API key/OAuth2 client/
OAuth2 password]); cookie jar (Proxy, Intruder, Scanner, Sequencer, Repeater, Extensions);
macros (recorder, per-param preset/derive, custom response-extraction, re-analyze, test).

## Network
Connections (platform auth Basic/Digest/NTLMv1/v2, timeouts, ordered upstream proxy
rules, SOCKS + DNS over SOCKS + bypass); TLS (negotiation, protocols/ciphers, unsafe
renegotiation, session resume, client certs PKCS#12/PKCS#11, custom CAs, Java SNI);
HTTP (redirect types, streaming responses, 100-continue, HTTP/1 keep-alive, default
HTTP/2); DNS (IP preference, hostname overrides, clear cache).

## UI / Suite
Side panel/Inspector widgets; message editor (views, fonts, themes, pretty print,
charsets, HTML rendering, search, hidden headers); hotkeys (must include Ctrl/Cmd);
display (theme, scaling, title-bar actions, zebra); REST API (port, bind, API keys);
updates (stable/early); memory (default half of RAM, min 256MB); temp dir; startup
("trust this project", pause tasks) and shutdown confirm; extensions (Java/Python/Ruby
environments, auto-reload, BApp auto-update); configuration library; response extraction
rules (start/end modes, regex group, escapes).

## Sluice design note
Own naming and layout; settings store must support project/user scope, per-setting
override, JSON import/export, and a library. Untrusted-project-file warning on import.
