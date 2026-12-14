# Decisions

| # | Decision | Reason |
|---|---|---|
| 1 | Modular monolith with Spring Modulith, AI in separate Python services | Keeps transactions simple while boundaries stay enforceable |
| 2 | Gradle wrapper with Kotlin DSL | Project preference; no global Gradle install needed |
| 3 | Spring Boot 4.2.0 with Modulith 2.2.0 | Both are releases. Initializr proposed the 2.2.0-M1 milestone, which was not used |
| 4 | Java 21 toolchain | Project preference |
| 5 | Flyway owns the schema; Hibernate only validates | Reviewable, repeatable changes |
| 6 | Docker databases on host ports 5433 and 27018 | Avoids clashes with locally installed servers |
| 7 | Short-lived JWT access token in memory, rotating refresh token in an HttpOnly cookie | No tokens in browser storage; reuse of an old refresh token ends the session |
| 8 | Business modules use SQL (`JdbcClient`); only identity uses JPA | Explicit queries, little mapping code |
| 9 | Claude API behind the assistant service, off by default | Patient data leaves the machine only when enabled |
| 10 | Display names are read with joins across module tables; writes go through the owning module | Avoids per-row lookups. A deliberate exception to module data ownership |
| 11 | Roles are a fixed enum; no permissions tables | Eight roles cover the screens; permissions can be added later |
| 12 | Alerts are polled; no SSE, no stored frames, no `detection_events` collection | Simpler, and keeps no images of patients |
| 13 | Emergency contact and insurance are patient columns; no refunds, claims, interaction table or notifications | Left out of this version |
| 14 | Forms use react-hook-form without Zod | The server is the validator and returns field errors |

Licensing to settle before any distribution: Ultralytics YOLO is AGPL-3.0. A closed-source commercial
product needs their paid license or a different detector.
