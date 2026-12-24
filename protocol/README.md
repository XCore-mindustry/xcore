# xcore-protocol

Canonical cross-service protocol for the XCore ecosystem.

## Mission
`xcore-protocol` is the canonical source of truth for XCore cross-service communication.

It defines:
- message schemas
- envelope structure
- route and stream metadata
- versioning and compatibility rules
- canonical fixtures
- generation inputs and tooling
- generated Java and Python protocol DTO/model artifacts, and TypeScript types for the website
- thin handwritten validation and repository-tooling support around generated artifacts
- cross-language compatibility tests

## Scope
This repository contains only **cross-process / cross-service wire protocol artifacts**.

### In scope
- event, command, and RPC contracts
- envelope definitions
- route metadata
- shared payload subtypes
- protocol fixtures and validation helpers
- generation configuration and generated Java/Python/TypeScript protocol artifacts

### Out of scope
- application business logic
- Discord handlers or presentation code
- Mindustry runtime integration
- Mongo persistence (the schemas of the MongoDB collections several components share live in
  [`storage/`](storage/README.md), next to the protocol but outside the published packages)
- app-specific reconnect/worker orchestration

## Repository Layout
- `docs/` — ADRs, architecture notes, policies, migration notes
- `spec/` — protocol specs, shared types, envelopes, routes, generation inputs
- `fixtures/` — valid, invalid, and legacy examples
- `generators/` — language generation config/templates/scripts
- `java/` — generated Java protocol artifacts for the canonical model surface
- `python/` — generated Python protocol package and thin helpers
- `typescript/` — generated TypeScript types the website uses (Discord account operations, staff applications)
- `compat/` — cross-language compatibility checks
- `storage/` — the shared MongoDB contract; not published, see [storage/README.md](storage/README.md)
- `scripts/` — validation and generation helper scripts

## Message Families

Eleven families are defined and in use; [PROTOCOL_SURFACE.md](PROTOCOL_SURFACE.md) lists every message, route and shared type:

- **Moderation** — ban, mute, warn, vote-kick, kick-banned, pardon, audit; RPCs to look up linked accounts and to give and take back a warn
- **Discord** — link-confirm, unlink, link-status, link-code, and the `discord.account.operation` RPC for linking and unlinking from the bot or the website
- **Maps** — list, inspect, preview, file, render, upload, remove, trash list, restore and load; uploads and removals can be conditional on the file's SHA-256
- **Cases** — player reports, report evidence, case notices, and staff applications from the website (`cases.application.submitted`)
- **Rating** — season lifecycle events, season reschedules, season prizes and their grants, and the rating side of account merges
- **Security** — permission changes, staff role sync and staff password reset RPC
- **Sentinel** — subnet rules: list, check, change, invalidate and sweep
- **Identity** — badges, badge colours, custom nicknames, join/leave
- **Chat** — chat messages, global chat, private messages, Discord ingress
- **Server** — heartbeat, server actions, remote console commands, player data cache reload
- **Telemetry** — Redis TTL snapshot payloads for Prometheus/Gateway telemetry aggregation

## Current Status

All canonical message families are defined with JSON Schema specs and canonical fixtures. Generated Java records (`org.xcore.protocol.generated.*`) and Python frozen dataclasses (`xcore_protocol.generated.*`) cover the supported generated protocol surface, including route-less telemetry snapshot payloads. The XCore plugin and the Discord bot both consume generated artifacts as their sole transport model where applicable. Cross-language compatibility checks and full CI validation chain are in place.

## Releases

The version lives in `pyproject.toml`. Each `protocol/vX.Y.Z` tag publishes the same version of both supported artifacts:

- Java: `org.xcore:xcore-protocol-java:X.Y.Z` from `https://maven.x-core.org/releases`
- Python: `xcore-protocol==X.Y.Z` from PyPI

Production consumers must use an exact released version. Git revisions and `-SNAPSHOT`
versions are only acceptable while developing the protocol itself. The release workflow validates
schemas, generated output, Java tests, Python tests, and distributable packages before publishing.

PyPI publishing uses Trusted Publishing, which PyPI binds to a repository, a workflow file and an
environment: register this repository's `.github/workflows/release.yml` with the `pypi`
environment before a protocol release. No Python package registry is self-hosted. Inside this repository
the plugin, the bot and the gateway build against the protocol in the same commit.

## See Also
- `docs/adr/ADR-001-protocol-first.md`
- `docs/architecture/protocol-overview.md`
- `docs/policies/versioning.md`
- `docs/policies/compatibility.md`
