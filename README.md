# 🍏 Isaac Foundation 🪨

<img align="left" width="200" src="https://raw.githubusercontent.com/slagyr/isaac-foundation/main/isaac-foundation.png" alt="isaac-foundation" style="margin-right: 20px; margin-bottom: 10px;">

[Isaac](https://github.com/slagyr/isaac) is a modular AI assistant. **Start here.** This is the
seed of the platform: the CLI dispatcher, config management, module loader, and the
berth extension machinery — and not much else. Everything else (the server,
sessions, LLM dispatch, tools, comms) is a module that plugs in.

<br>

[![Foundation](https://github.com/slagyr/isaac-foundation/actions/workflows/ci-tests.yml/badge.svg)](https://github.com/slagyr/isaac-foundation/actions/workflows/ci-tests.yml) 
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Clojure](https://img.shields.io/badge/Clojure-1.11%2B-blue?logo=clojure)](https://clojure.org)
[![Babashka](https://img.shields.io/badge/Babashka-1.3%2B-red?logo=clojure)](https://babashka.org)
[![Java](https://img.shields.io/badge/Java-21%2B-orange?logo=openjdk)](https://openjdk.org/)

<br clear="left">

## Install

With Homebrew:

```sh
brew install slagyr/tap/isaac
```

Add `--HEAD` for the latest unreleased `main` instead of the latest tag.

Or run it from a source checkout, which needs Java 21+ and
[Babashka](https://babashka.org/):

```sh
git clone https://github.com/slagyr/isaac-foundation.git
cd isaac-foundation
bb isaac --help
```

## Quick start

1. Scaffold a configuration in `~/.isaac`:

   ```sh
   isaac init
   ```

2. Add modules. Start with `isaac.agent` (crews, sessions, models and tools) and
   `isaac.http` (the HTTP host):

   ```sh
   isaac modules install isaac.agent isaac.http
   ```

3. Configure a crew, a provider and any comms in `~/.isaac/config/`, then run
   `isaac prompt "..."` for a single turn or `isaac server` for the long-lived
   process. `isaac help` lists every command your modules add.

## Modules

`isaac modules available` lists the modules you can install by name. The list
comes from the [module index](https://github.com/slagyr/isaac/blob/main/modules.edn),
and each module's own README explains its setup.

The foundation ships only the commands it needs to configure itself, and built-in
berths (`:isaac/cli`, `:isaac.config/schema`, `:isaac.config/check`). Modules declare
their own berths and contribute to others' via `isaac-manifest.edn` — the
platform uses the same extension API that third-party modules do. Add your own by
publishing a repository with a manifest and declaring it under `:modules` in your
config.

## What's here

- `isaac.foundation.main` / `isaac.foundation.cli.registry` — CLI dispatch; commands arrive as `:isaac/cli`
  berth contributions from module manifests.
- `isaac.foundation` — Tier-1 public API facade for module authors (see
  [FOUNDATION.md](FOUNDATION.md)).
- `isaac.foundation.module.*` — module discovery (tools.deps coordinates in user
  config), manifest reading/validation, berth processing.
- `isaac.foundation.config.*` — config loading, schema composition
  (`:isaac.config/schema` berth), validation checks (`:isaac.config/check`
  berth), entity files, companions.
- `isaac.foundation.schema.*` — schema runtime: lexicon extensions, dynamic schema,
  `[:registered-in? ...]` validation.
- Shared utilities: `isaac.foundation.fs`, `isaac.foundation.logger`, `isaac.foundation.nexus`,
  `isaac.foundation.scheduler.runtime`, `isaac.foundation.shell`, `isaac.foundation.config.root`.

## Development

Babashka-first. Run things with:

```sh
bb isaac --help    # the CLI
bb spec            # speclj specs (60s timeout)
bb features        # gherclj acceptance tests (60s timeout; skips @slow, @wip)
bb features-slow   # launcher/subprocess @slow features only (60s timeout)
bb ci              # spec + fast features (60s timeout)
```

From the JVM, compose `:test` with a runner alias (shared test deps live in
`:test` only). Prefer the `bb jvm-*` tasks — they enforce the same 60s
timeout as `bb spec` / `bb features`:

```sh
bb jvm-spec            # clj -M:test:spec
bb jvm-features        # clj -M:test:features
clj -M:test:mutate     # mutation testing (no timeout; not part of ci)
```

The spec tree is exported for consumers as
`io.github.slagyr/isaac-foundation-spec` (`:deps/root "spec"`): step
definitions, the marigold fixture world, and the marigold fixture modules.

Consumers should depend on a tagged release (not `:local/root`). Published tags
are immutable — see [RELEASE.md](RELEASE.md).

```clojure
io.github.slagyr/isaac-foundation
{:git/url "https://github.com/slagyr/isaac-foundation.git"
 :git/tag "v0.1.1"
 :git/sha "36e4a6f10a02b86008eb81aaa20b057387bb4c7a"}
```

Use the `:dev-local` alias in sibling repos to override back to
`../isaac-foundation` while developing in the monorepo.

The boundary gates (`spec/isaac/foundation_boundary_spec.clj`,
`spec/isaac/foundation_module_boundary_spec.clj`) are permanent guards that
foundation and module code stay on the documented public API.
