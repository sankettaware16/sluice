provenance: public-docs

# Message model

Sources: RFC 9110 (semantics), RFC 9112 (HTTP/1.1 framing), RFC 9113 (HTTP/2), RFC 6455
(WebSocket); docs: tools/proxy, tools/message-editor, http2/http2-basics-for-burp-users,
http2-normalization-in-the-message-editor; Montoya Javadoc (concepts only).

## Purpose
Immutable value types shared by every module: HttpHeaders, HttpRequest, HttpResponse,
WebSocketFrame. Modules never share mutable messages; edits create new instances.

## Rules
- Headers keep order, original case and duplicates; lookup is case-insensitive.
- Body is bytes; text decoding is a view concern (charset from Content-Type, else UTF-8).
- Raw preservation: the model stores what was on the wire. Editors may produce malformed
  messages (bad line endings, missing Host); serialising must not normalise silently.
- HTTP/2: stored as pseudo-headers (:method :path :scheme :authority :status) plus
  regular headers, protocol = HTTP_2. A readable HTTP/1-style rendering is a derived view
  (normalisation), and converting a normalised message back to h2 is the engine's job.
- Streaming vs buffered: a body is either a complete byte array or marked STREAMING
  (not retained in memory); this is a flag on the message, set by the engine.
- WebSocket frame: direction, opcode (text/binary/ping/pong/close), payload bytes, fin.

## Edge cases
Duplicate headers; obs-fold; header name with spaces (kept verbatim); empty body vs absent
body; Content-Length mismatch (kept, flagged by engine, not corrected unless the
"update Content-Length" setting is on).

## Interop
Persistence stores messages as (serialised bytes, protocol, metadata). Engine, history,
repeater, intruder and scanner all consume this model.

## Revision 2 (defects fixed)
- Structural equals/hashCode on HttpRequest, HttpResponse, WebSocketFrame (Arrays.equals/hashCode).
- Target: parsed scheme/host/port/path/query from origin-form or absolute-form (IPv6 literals handled).
- Params: query, url-encoded body, Cookie header, multipart/form-data text parts, decoded values. JSON/XML insertion points are scanner-side parsers, listed as OPEN.
- withBody clears the streaming flag; HttpResponse.toHttp1Bytes added (shared Wire helper).
- MessageMetadata: source tool, timestamp, remote address, optional TLS info (persistence key).
- body() stays a safe copy; bodyUnsafe()/payloadUnsafe() are engine-only, callers must not mutate.
