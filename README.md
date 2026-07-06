# Distributed Online Betting Platform

Android client communicating with a distributed Java backend using TCP sockets.

A horizontally-shardable betting platform built from scratch on raw TCP sockets —
no HTTP frameworks, no ORMs, no `java.util.concurrent`. Game data is sharded across
worker nodes by hash, aggregate queries run as a real MapReduce job, and each game
node has an active replica that a client fails over to automatically if the
primary crashes mid-session.

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Architecture](#architecture)
- [Technologies](#technologies)
- [System Design](#system-design)
- [Screenshots](#screenshots)
- [Installation](#installation)
- [How it Works](#how-it-works)
- [License](#license)

## Overview

The platform lets **players** browse a catalog of games, filter them by popularity,
risk level and stake size, place bets, rate games, and top up their balance — all
from a native Android app. **Managers** operate a separate console application to
publish new games, retire or edit existing ones, and pull real-time profit/loss
reports aggregated across the whole cluster.

Under the hood, none of that is served by a single process. Games are sharded
across an arbitrary number of **Worker** nodes by a hash of the game name, search
and reporting queries are computed with a genuine **Map → Reduce** pipeline, bet
outcomes are drawn from a dedicated **cryptographically-verifiable random number
service**, and each shard has a live **replica** that keeps itself in sync so a
node crash doesn't take player data down with it.

## Features

**Player**
- Browse and filter games by star rating, risk level (low / medium / high) and
  stake category (`$` / `$$` / `$$$`)
- Place bets and see win/loss results in real time
- Rate games (1–5 stars, weighted running average)
- Top up balance and view personal profit/loss history

**Manager**
- Publish new games from a JSON description (console app)
- Remove or edit existing games (risk level changes recompute the payout table
  and jackpot automatically)
- Pull aggregated profit/loss reports per game-provider and per player

**Platform / distributed computing**
- Consistent hash-based sharding of games across N worker nodes
- MapReduce-style search and statistics aggregation through a dedicated Reducer
- Active replication with automatic failover — a dead primary node doesn't lose
  live search results, bet processing, or accumulated statistics
- A separate Secure Random Generator service, decoupled from the Workers over
  TCP, using a producer-consumer buffer so bet payouts never wait on network
  latency for randomness
- HMAC-style SHA-256 verification of every random number, so a Worker can prove
  the number it received wasn't tampered with in transit

## Architecture

```mermaid
flowchart TB
    Android["📱 Android App<br/>(TCP client)"]
    ManagerApp["🖥️ Manager Console App"]

    subgraph Cluster["Distributed Backend"]
        direction TB
        Master["Master<br/>multithreaded TCP server · :5000<br/>hash routing + replication"]
        W1["Worker 1<br/>GameStore + PlayerStore"]
        W2["Worker 2<br/>GameStore + PlayerStore"]
        WN["Worker N …"]
        Reducer["Reducer<br/>multithreaded TCP server · :7001"]
        SRG["Secure Random Generator<br/>multithreaded TCP server · :8001<br/>producer/consumer + SHA-256"]
    end

    Android <-->|"SEARCH · PLAY · ADD_BALANCE · RATE_GAME"| Master
    ManagerApp <-->|"ADD_GAME · REMOVE_GAME · EDIT_RISK · STATS"| Master

    Master <-->|"H(gameName) mod N"| W1
    Master <-->|"H(gameName) mod N"| W2
    Master <-->|"H(gameName) mod N"| WN

    W1 -.->|"replica of"| W2
    W2 -.->|"replica of"| WN

    W1 -->|"partial results"| Reducer
    W2 -->|"partial results"| Reducer
    WN -->|"partial results"| Reducer
    Reducer -->|"reduced result"| Master

    W1 <-->|"random number request"| SRG
    W2 <-->|"random number request"| SRG
    WN <-->|"random number request"| SRG
```

Every arrow above is a plain TCP socket — there is no HTTP, no message broker, and
no shared database between components.

## Technologies

- **Java** (backend) — raw `ServerSocket`/`Socket`, no networking libraries
- **Concurrency** — `Thread`, `synchronized`, `wait`/`notify` exclusively (no
  `java.util.concurrent`), used for atomic balance checks, the SRG producer/consumer
  buffer, and safe multi-worker fan-out
- **Android (Java)** — AppCompat + Material Components, background `Thread`s for
  every network call so the UI never blocks
- **Gradle** / Android Gradle Plugin
- **SHA-256** (`java.security.MessageDigest`) + `SecureRandom` for verifiable
  random number generation
- Hand-rolled JSON parsing on both ends — a deliberate constraint (no Gson/Jackson),
  which also means zero JSON-library dependency conflicts between modules

## System Design

**Hash-based sharding.** When a game is published, the Master computes
`NodeId = |H(GameName)| mod NumberOfWorkers` and routes it to that Worker. The
same formula is recomputed for every later `PLAY`, `EDIT_RISK` or `REMOVE_GAME`
call, so lookups stay O(1) with no directory service.

**MapReduce aggregation.** `SEARCH` and the manager's profit/loss reports are not
answered by one node — the Master fans the query out to every Worker in parallel
(*Map*), each Worker computes its local partial result, and a dedicated **Reducer**
node merges all partials into one final answer (*Reduce*), exactly matching the
`map(key,value) → reduce(key, [values])` model.

**Active replication & failover.** Every game is also written to a replica Worker
(`(primaryIndex + 1) mod N`). If the primary is unreachable, the Master transparently
retries the bet on the replica — and afterwards replicates the *outcome* back to
whichever node didn't serve the request, so both copies stay numerically identical.
A node crash never loses in-flight bets or historical stats.

**Producer-consumer secure randomness.** Each Worker keeps a small ring buffer of
pre-fetched random numbers per game, filled continuously by a background producer
thread talking to the Secure Random Generator over TCP. Bet resolution pulls from
that buffer (consumer) instead of paying network latency on every single spin.
Every number is shipped with `sha256(number + sharedSecret)`; the Worker recomputes
the hash and rejects anything that doesn't match.

**Concurrency safety.** Balance checks and deductions happen inside a single
`synchronized` method (check-then-act is atomic), so two simultaneous bets from
the same player can never both succeed against insufficient funds.

## Screenshots

| Main Screen | Search Games | Play Screen |
|:---:|:---:|:---:|
| ![Main Screen](docs/screenshots/01_main_screen.png) | ![Search Games](docs/screenshots/02_search_games.png) | ![Play Screen](docs/screenshots/03_play_screen.png) |

| Win Overlay | Loss Overlay |
|:---:|:---:|
| ![Win Overlay](docs/screenshots/04_win_overlay.png) | ![Loss Overlay](docs/screenshots/05_loss_overlay.png) |

| Balance | Statistics |
|:---:|:---:|
| ![Balance](docs/screenshots/06_balance.png) | ![Statistics](docs/screenshots/07_statistics.png) |

## Installation

**Prerequisites:** JDK 17+, Android Studio (SDK 34+ / an emulator or device).

**1. Backend — compile once:**

```bash
javac -d out -encoding UTF-8 $(find master worker reducer manager shared srg -name "*.java")
```

**2. Start the cluster** (each in its own terminal, in this order):

```bash
java -cp out srg.SRGServer 8001

java -cp out worker.Worker 6001 localhost:8001
java -cp out worker.Worker 6002 localhost:8001   # add as many as you like

java -cp out reducer.Reducer 7001

java -cp out master.Master 5000 localhost:7001 localhost:6001 localhost:6002
```

**3. Manager console app:**

```bash
java -cp out manager.ManagerApp localhost 5000
```

**4. Android app:** open the project in Android Studio and run `app` on an
emulator or device. The client defaults to `10.0.2.2:5000` (the emulator's
alias for the host machine's `localhost`), matching the Master started above.

## How it Works

1. A manager publishes a game as JSON; the Master hashes its name to pick a
   primary Worker and replicates the same write to that shard's replica.
2. A player opens **Search**, picks filters; the Master fans the query out to
   every Worker, the Reducer merges the partial matches, and the deduplicated
   list comes back to the app.
3. The player taps a game and places a bet. The Master routes `PLAY` to the
   game's primary Worker (falling back to the replica if the primary is down).
   The Worker pulls a pre-fetched, SHA-256-verified random number from its SRG
   buffer, resolves it against the game's risk-tier payout table, and atomically
   updates the player's balance and the game's running profit/loss — then the
   Master replicates that exact outcome to the other node so the shard stays in
   sync.
4. A manager later asks for profit/loss per provider or per player; the same
   Map → Reduce pipeline answers it from live in-memory data across every Worker.

## License

All Rights Reserved — see [LICENSE](LICENSE). The code is public for portfolio
and review purposes; reuse, copying or redistribution require prior written
permission from the author.


