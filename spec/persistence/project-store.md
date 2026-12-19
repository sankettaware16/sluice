provenance: public-docs

# Project store

Sources: docs desktop/projects (create/manage project files), settings/project/automatic-backup,
settings/suite/startup-behavior (untrusted project files), SQLite docs (WAL, user_version, VACUUM INTO).
CE walkthrough: CE offers temporary projects only; disk projects, save-copy and import are locked there.

## Behaviour
- A project is one SQLite file (or a temporary in-memory-like file deleted on close).
- Schema version in PRAGMA user_version; forward-only migrations applied in one transaction each;
  opening a newer-than-known version fails with a clear error (never downgrade or guess).
- Crash safety: WAL journal, synchronous=NORMAL, one transaction per logical write.
- Tables (v2): messages(id, tool, ts_ms, remote, tls_json, protocol, request BLOB, response BLOB,
  comment), settings(key, value, scope), meta(key, value).
- v1 -> v2: adds messages.comment and an index on (tool, ts_ms).
- Messages are stored with a lossless binary codec (no normalisation; malformed stays malformed).
- Snapshot: VACUUM INTO a new file while the project stays open. Save copy = snapshot.
- Config export/import: project settings as a flat JSON object; import validates and applies
  atomically. Untrusted-import warning is a UI concern.

## Threading
Single writer connection guarded by a lock; reads use the same connection (project sizes make
this acceptable); long scans write through the bus consumer, never the UI thread.

## Edge cases
Missing response (request only), empty bodies, non-ASCII header values, very large bodies
(stored as blobs), reopen after unclean shutdown (WAL recovery).
