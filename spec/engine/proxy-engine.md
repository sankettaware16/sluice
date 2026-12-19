provenance: public-docs

# Proxy engine

Sources: RFC 9110 (semantics, CONNECT, hop-by-hop headers), RFC 9112 (HTTP/1.1 framing:
Content-Length, chunked), RFC 9113 (HTTP/2, ALPN h2), RFC 6455 (WebSocket upgrade, frames),
RFC 8446/5246 (TLS), RFC 1928 (SOCKS5); docs: tools/proxy, proxy/manage-certificates,
proxy/invisible, settings/tools/proxy, settings/network/{connections,tls,http,dns},
http2/*. Behaviour: CE walkthrough (default listener 127.0.0.1:8080, per-host certs,
default intercept rules).

## Module split (each owns an interface, depends on nothing concrete)
- `sluice-proxy`: transport (Netty), listener, TLS/CA, protocol codecs, pipeline.
- Interfaces owned by core: `MessageSink` (traffic log), `InterceptGate`, `Rewriter`,
  `ScopeMatcher`, `HostResolver`. The engine only calls these.

## Listener config (project setting, per listener)
bind address, port, enabled, invisible, redirect host/port, force TLS, certificate mode
(per-host CA-signed | single self-signed | CA-signed for named host | PKCS#12 file), TLS
protocol set, HTTP/2 allowed. Default listener 127.0.0.1:8080 per-host. Changing/removing a
listener at runtime closes it gracefully; in-flight exchanges finish.

## Connection handling
1. Accept; peek first bytes. Request line `CONNECT host:port` -> tunnel handling.
   Plain request line (absolute-form) -> forward proxy request. Origin-form on a listener
   with invisible mode -> destination from Host header (or redirect setting).
   SOCKS5 greeting (0x05) on a SOCKS-enabled listener -> SOCKS handling. Anything else:
   if TLS ClientHello (0x16) in invisible mode -> terminate TLS, SNI gives the host.
2. CONNECT: reply 200, then peek: ClientHello -> MITM unless host matches pass-through
   (then blind byte relay, no logging of content); other bytes -> treat as plain HTTP
   inside the tunnel.
3. MITM TLS: leaf certificate for SNI/host signed by Sluice CA (cache per host); ALPN offers
   h2 and http/1.1 when allowed; upstream connection negotiates independently.
   On client TLS failure for a host, optionally add it to pass-through (setting).
4. Upstream routing: first matching host mapping/DNS override, then upstream proxy rules
   (first match wins; none = direct), then SOCKS upstream, with per-host client certificate.

## HTTP/1.1
Framing per RFC 9112: Content-Length, chunked (decode for the model; remember it was
chunked), close-delimited responses, 100-continue, HTTP/1.0, keep-alive. Malformed input is
preserved (never silently fixed): the exchange carries a `malformed` flag. Hop-by-hop
header handling follows settings (strip Proxy-*, Connection management). Unpack
gzip/deflate/br for the model view only when the setting is on; the wire stays intact
unless the user edits.

## HTTP/2
Frames, HPACK, streams, flow control via Netty codec. Model holds pseudo-headers. Readable
normalisation = derived HTTP/1-style text; edits convert back to frames (pseudo-header
order kept). Downgrade to HTTP/1.1 per setting. h2c prior-knowledge supported on plain
listeners. Responses may stream; request smuggling-style edits (header injection with
newlines) pass through only when the user edits in the raw view.

## WebSocket
Upgrade recognised on 101; thereafter frames are relayed message-by-message. Each frame is a
WebSocketFrame event; intercept rules for client->server, server->client, in-scope only.
Edit/drop supported per frame; fragmentation preserved; permessage-deflate negotiated
transparently when not stripped (setting strips Sec-WebSocket-Extensions).

## Intercept engine
State: global on/off (default off), request and response rules (ordered; AND/OR; match
types: domain/IP/protocol/HTTP method/URL/file extension/request/cookie name or value/
header/body/param name or value/listener port/status code/MIME/etc.; relationship
matches/does not match/contains parameters/is in scope; regex). A matched message is held
in a queue; the user (UI or API) resolves it with forward (possibly edited), drop, or
forward-and-intercept-response. Per-message timeout none; held messages survive until
resolved; shutting down drops them with an event. Never blocks Netty IO threads: held
exchanges park in the queue and resume on a worker.

## Match and replace
Ordered rules, each: enabled, type (request header/body/first line/param, response
header/body), match (literal or regex), replace, comment. Applied after intercept edits for
requests, and before intercept for responses, per setting. Rules never apply twice per
exchange direction. Invalid regex rejected at save.

## Scope
Include and exclude lists of (protocol, host regex or glob, port, file/path prefix);
advanced mode, simple prefix mode; exclude wins. Queried via `ScopeMatcher`; used by
intercept rules, history logging ("stop logging out-of-scope") and tools.

## Host mapping / DNS
Hostname -> IP overrides (enable per rule); IPv4/IPv6 preference; DNS cache with clear.

## CA
Generate RSA-2048 (or EC P-256) root at first run, validity 10y, stored in the user data
dir with 0600 perms; per-host leaf valid ~1y with SAN (DNS or IP), cached in memory. Export
DER/PEM, import (PKCS#12/PEM+key), regenerate (invalidates cache). Documented Firefox and
Chromium import steps in first-run help.

## Persistence/events
Every completed exchange publishes `ExchangeCompleted(request, response, metadata)` on the
bus and is written via the traffic sink. Failures publish `ExchangeFailed` (reason, phase).

## Threading and resources
Netty event loops for IO; a bounded worker pool for rewriting, logging, interception parking;
all channels closed on every exit path (try/finally in handlers, idle timeouts); body size
cap for buffered model (larger => streaming flag, not retained).

## Edge cases
Absolute vs origin form mix; Host header mismatch; IPv6 literal hosts; CONNECT to IP;
trailers; Expect: 100-continue; zero-length chunked; upstream closes mid-body; client aborts;
HTTP/2 GOAWAY; WebSocket close handshake; non-HTTP over CONNECT (relay blind).

## Verification (exit)
Headless: local origin server (HTTP and HTTPS), client through Sluice with CA trusted: request
logged, response intact, bytes equal to direct fetch. Intercept hold/forward/drop test.
Scope and match/replace tests. Browser run in Firefox/Chromium for the demo.

## Implementation status (slice 1)
Built and tested (sluice-proxy, dev.sluice.proxy): CA (generate, per-host leaf, PKCS#12 save/load 0600,
PEM/DER export), listener on configurable bind/port, plain forward-proxy (absolute-form), invisible
origin-form via Host header, CONNECT with TLS interception (leaf per host), upstream HTTP/HTTPS with
optional certificate/host-name verification, intercept hold/edit/forward/drop via InterceptQueue,
match/replace (headers and bodies, both directions), scope matcher interface + PatternScope, traffic
sink with TLS metadata, 502 on upstream failure.
Deviations from spec (all in OPEN.md): messages are buffered and re-framed (chunked bodies arrive as
Content-Length; transfer coding is not preserved on the wire); one upstream connection per exchange;
CONNECT assumes TLS inside the tunnel; max body 32 MiB; verification so far is by automated tests with
a Java client, not yet a real browser.
Slice 2 added (tested): Routing interface (core) with host mapping, upstream HTTP proxy and SOCKS5 routes
(Netty proxy handlers; the proxy resolves the target), TLS pass-through (blind relay, nothing logged),
TunnelSniffer (TLS vs plain HTTP inside CONNECT). Browser runs: Chrome 151 and Firefox 161 verified.
Slice 3 added (tested): WebSocket relay + intercept. FrontendHandler detects Upgrade: websocket and
delegates to WebSocketUpgradeHandler, which opens an upstream connection, forwards the upgrade HTTP
request, and on 101 swaps both pipelines to WebSocket frame codecs (WebSocket13FrameDecoder/Encoder).
WebSocketRelayHandler converts Netty frames to the core WebSocketFrame model, runs each through a
WebSocketGate (hold/edit/forward/drop like InterceptGate), publishes to TrafficSink.webSocketFrame,
and forwards to the peer channel. Sec-WebSocket-Extensions stripped to prevent double compression.
Core: WebSocketGate interface + PASS_THROUGH default. TrafficSink extended with webSocketFrame/webSocketClosed.
ProxyServer now accepts an optional WebSocketGate (defaults to PASS_THROUGH for backward compatibility).
Slice 4 added (tested): HTTP/2 browser support via ALPN negotiation. TLS contexts now advertise
both h2 and http/1.1. After TLS handshake, ApplicationProtocolNegotiationHandler installs either
Http2FrameCodec+Http2MultiplexHandler (h2) or keeps existing HTTP/1.1 codecs. Http2FrontendHandler
converts h2 pseudo-headers and data frames into the HTTP/1.1 model, runs the same intercept/rewrite
pipeline, and sends responses back as h2 frames. Upstream is always HTTP/1.1 (normalisation).
Protocol.HTTP_2 is set on the model for h2-originated requests.
Not built: invisible TLS via SNI, SOCKS inbound,
per-host client certs, DNS cache/IP preference, listener management
and CA import/regenerate UI, streaming responses, keep-alive pooling, decompression views.
