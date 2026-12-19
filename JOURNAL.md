# JOURNAL
## 2026-12-19
- Phase 0 done: toolchain (JDK 21, Node 20, Maven 3.10.3 at ~/opt/maven), spec/00.
- Phase 1 (docs + Community archive listing) done: spec/01-feature-inventory, -docs-scanner, -docs-settings, -issue-catalogue (183 types).
- Declined: diff against full-edition jar (decisions/001). spec/01-delta.md is built from docs markers instead.
- Next: spec/01-delta.md, Phase 2 specs per module, then Phase 3 skeleton (sluice-core).
- Community jar listed (archive-listing): 53,587 entries; issue index extracted -> spec/01-issue-catalogue.md (183 types).
- Phase 3 started: parent pom + sluice-core (EventBus, Settings project/user override), 3 tests green (mvn test).
- In flight: nothing half-written. Next: spec/01-delta.md from docs markers, Phase 2 module specs (docs first per area), then message model + persistence in sluice-core.
- Pro-jar listing declined again (decisions/001). Delta written from docs (spec/01-delta.md).
- Issue index sanity check: all 183 rows have severity (earlier "2 missing" was a miscount).
- Decisions 003 (AI post-1.0), 004 (try REA reconstruction tool once a module exists).
- Next: Phase 2 module specs (proxy engine first), then message model in sluice-core.
- Delta reordered (message model + persistence before engine; parity skeleton in Phase 4); reconciliation is now a gate (status NOT CLEAN).
- LICENSE (Apache-2.0), NOTICE, README written.
- Message model specced (spec/model/message-model.md) and built: HttpHeaders, HttpRequest, HttpResponse, WebSocketFrame, Protocol. 7 tests green.
- Next: persistence (SQLite, schema-versioned) in sluice-core; CE UI walkthrough (spec/01-ce-walkthrough.md, needs a display); then proxy engine spec + build.
- Display ladder: DISPLAY=:1 present, Xvfb + import available, xdotool missing -> CE walkthrough feasible, deferred until after persistence.
- Model rev 2 done (equality, Target/Params parsing, metadata, unsafe accessors, response serialisation); NOTICE amended. 12 tests green.
- Next: persistence (SQLite JDBC, schema-versioned), then proxy engine spec, then CE walkthrough.
