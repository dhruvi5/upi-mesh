# UPI Offline Mesh

A Spring Boot backend for **UPI-style payments made with no internet**. An encrypted payment hops phone-to-phone (Bluetooth-style mesh) until any phone gets a signal and uploads it. The server decrypts it, checks it, and settles it **exactly once**, even when several phones upload the same payment at the same moment.

![Dashboard](docs/dashboard.png)

## The problem

In a basement, a village or a crowded stadium there is often no data signal, so UPI fails. Phones nearby can still talk to each other over Bluetooth. If a payment could travel through those phones until one of them reaches the internet, the payment would still go through. That raises three hard questions, and this project answers each one:

| Question | Answer in this project |
|---|---|
| Strangers' phones carry my payment. Can they read or change it? | **Hybrid encryption.** RSA-OAEP (SHA-256) wraps a fresh AES-256-GCM key per packet. Only the server can decrypt, and GCM's auth tag rejects any modified byte. |
| Five phones reach the internet and all upload my payment. Am I charged five times? | **Exactly-once settlement.** SHA-256 of the ciphertext is claimed atomically with `ConcurrentHashMap.putIfAbsent`; losers get `DUPLICATE`. A unique DB index on the hash is the backstop. |
| Can someone record a packet and replay it next week? | **Freshness window.** The signing time and a random nonce are *inside* the encryption, so relays can't alter them. Packets older than 24 h are rejected as `STALE`. |

## Architecture

```mermaid
flowchart LR
    A[Sender phone<br/>offline] -- encrypted packet --> B[Relay phones<br/>can't read it]
    B -- gossip, TTL-1 per hop --> C1[Bridge 1]
    B --> C2[Bridge 2]
    B --> C3[Bridge 3]
    C1 & C2 & C3 -- POST /api/bridge/ingest<br/>same packet, same moment --> S

    subgraph S[Spring Boot server]
      direction TB
      H[SHA-256 hash] --> I{Idempotency<br/>putIfAbsent}
      I -- lost race --> D[DUPLICATE]
      I -- won --> X[Decrypt RSA-OAEP + AES-GCM]
      X -- bad tag --> V[INVALID]
      X --> F{Fresh? ≤ 24 h}
      F -- no --> ST[STALE]
      F -- yes --> L[@Transactional settlement<br/>row locks in fixed order]
      L --> DB[(Ledger<br/>unique packet hash)]
    end
```

**Settlement** locks both account rows with `SELECT … FOR UPDATE`, always in alphabetical order of UPI ID so A→B and B→A running together can't deadlock. Debit, credit and the ledger row commit together or not at all. Business failures (unknown account, insufficient funds) are stored as `REJECTED` rows, so the same packet can't be retried for free.

## Run it

Requires Java 21.

```bash
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
```

- Dashboard: http://localhost:8080 — click **Run full demo**
- Terminal walkthrough: `./demo.sh` (prettier with `jq` installed)
- H2 console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:upimesh`, user `sa`)

```bash
./mvnw test
```

## API

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/bridge/ingest` | **Real upload endpoint.** Body: `MeshPacket`; header `X-Bridge-Id`. Returns `SETTLED`, `DUPLICATE`, `REJECTED`, `INVALID` or `STALE`. |
| `GET` | `/api/accounts` | Balances |
| `GET` | `/api/transactions` | Ledger, newest first |
| `GET` | `/api/server-key` | Server RSA public key (what a phone would download) |
| `POST` | `/api/mesh/inject` | Demo: a phone creates an encrypted payment offline |
| `POST` | `/api/mesh/gossip` | Demo: one gossip round between phones |
| `POST` | `/api/mesh/flush` | Demo: all online bridges upload **in parallel** |
| `POST` | `/api/mesh/devices/{id}/online?value=true` | Demo: toggle a phone's internet |
| `POST` | `/api/mesh/reset` | Demo: reset devices and ledger |

## Tests

| Test | What it proves |
|---|---|
| `concurrentDuplicateUploadsSettleExactlyOnce` | 8 threads upload the same packet behind a `CountDownLatch` start gun → 1 `SETTLED`, 7 `DUPLICATE`, money moves once |
| `manyDifferentPaymentsInParallelKeepTotalMoneyConstant` | 40 cross-payments on 8 threads → total money in the system is unchanged (no lost updates, no deadlock) |
| `tamperedPacketIsInvalidAndMovesNoMoney` | One flipped byte → `INVALID`, balances untouched |
| `stalePacketIsRejected` | 48 h-old packet → `STALE` |
| `insufficientFundsIsRecordedAsRejected` | Rejected once, re-upload is `DUPLICATE` |
| `paymentGossipedToThreeBridgesSettlesOnce` | Full mesh flow end to end |
| `HybridCipherTest` | Round trip, randomised output, tamper detection, wrong key, truncated packet |

## Project layout

```
crypto/      HybridCipher (pure JDK), HybridCryptoService, ServerKeyHolder
service/     BridgeIngestionService, IdempotencyService, SettlementService
mesh/        VirtualDevice, MeshSimulatorService
model/       Account, Transaction   repository/  Spring Data JPA
web/         REST controllers + error handling     config/ demo data
```

## Known limitations (honest list)

- **No sender authentication yet.** Anyone holding the server's public key can create a packet "from" any account. Real UPI uses the device-bound key + UPI PIN; see roadmap.
- **Offline double-spend.** A sender could pay two people offline with the same balance; the second is rejected at settlement, after the receiver already trusted it.
- **Single instance.** The idempotency map is in memory; the DB unique index protects correctness across restarts/instances, but not the fast path.
- **Key in memory.** The RSA key is generated at startup; restarting invalidates in-flight packets.
- The mesh is simulated in software; there is no Android client.

## Roadmap

- [ ] Ed25519 sender signatures + per-device offline spending limit (fixes the first two limitations)
- [ ] Redis `SET NX EX` idempotency for multi-instance deployments
- [ ] PostgreSQL + Flyway migrations + Docker Compose
- [ ] GitHub Actions CI
- [ ] k6 load test with Prometheus / Grafana metrics
- [ ] Key rotation via a KMS

## Credits

Inspired by [perryvegehan/UPI_Without_Internet](https://github.com/perryvegehan/UPI_Without_Internet). Rebuilt from scratch.
