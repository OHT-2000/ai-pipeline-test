# ADR-001 — Java 21 / Spring Boot modular monolith with Maven

- Status: proposed (pending Product Owner/architecture approval)
- Date: 2026-12-11 · Deciders: Solution Architect, Tech Lead (proposed)
- Requirements: SRC-1 "modern JAVA for backend"; NFR-003…NFR-006, NFR-010

## Context
The organisation standard is Java, and the MVP has one deployable business capability (a marketplace)
with strongly coupled transactional rules (bid → auction close → order → payment → ledger). Splitting
into services would add distributed transactions and operational cost without a demonstrated need.

## Decision
Build one Spring Boot 3.3 application on Java 21, packaged as a single jar and container image, with
package-by-feature modules and four layers per module (`api → application → domain ← infrastructure`).
Use Maven with a single module and enforce boundaries with ArchUnit tests.

## Alternatives considered
- Microservices per bounded context: rejected — distributed consistency for bid/order/payment, no scaling
  evidence, higher operational burden for the team size implied by the brief.
- Quarkus/Micronaut: viable, rejected because the organisation standard and known-how are Spring.
- Multi-module Maven build: rejected for baseline 1 — slows the loop and encourages layer-first modules;
  revisit if module count or build time grows.

## Consequences
- One transaction can cover bid, close, order and ledger writes.
- The scheduler runs in-process; a single active instance is an accepted limitation (EXC-09, ADR-006).
- Boundary discipline must be enforced by tests, not by the compiler.
- Scaling is vertical or by read replicas, sufficient for the stated workload.
