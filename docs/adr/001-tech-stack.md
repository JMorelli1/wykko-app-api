# Technology Stack Evaluation & Decision

**Status:** Proposed    
**Date:** 2026-10-01    
**Related Documents:** WYKKO SLA v1.1, Requirements Traceability Document

## Context

The approved SLA requires a responsive web app (phone/tablet/laptop), role-based access (administrator, scorekeeper), accurate scoring/calculation/posting under concurrent rings and scorekeepers, and about a 9 week delivery schedule. Hosting platform/ownership is unresolved and is treated separately from this decision.

## Options Considered


| Area | Options | Key tradeoff |
|---|---|---|
| **UI** | React (TS), Vue 3, Angular | React/Vue both fit well; Angular's learning curve (RxJS, DI) is more than this scope needs for the timeline |
| **Backend** | Spring Boot (Java), NestJS (TS), Django/DRF (Python) | Spring Boot and NestJS both give static typing (fewer runtime calculation bugs); Django is fastest to bootstrap but relies on team discipline for type safety it doesn't enforce by default |
| **Database** | PostgreSQL, MySQL, MongoDB | Postgres and MySQL both support the needed constraints; Postgres's constraints most directly enforce rules like score range and no-duplicate-score-per-judge at the schema level. MongoDB is a weak fit as the domain is naturally relational |
| **Auth** | Spring Security + JWT, session-based | Spring Security's role-based method security is mature and maps cleanly to the two-role model (admin, scorekeeper) |
| **Testing** | JUnit + Testcontainers, Jest + Supertest | Testcontainers allows integration tests against a real disposable Postgres instance which most directly validates the Calculate/Post/Un-post lifecycle |

## Decision

- **Frontend:** React + TypeScript
- **Backend:** Java + Spring Boot (Spring Web, Spring Security, Spring Data JPA/Hibernate)
- **Database:** PostgreSQL
- **Auth:** Spring Security, JWT, two roles (admin, scorekeeper)
- **Testing:** JUnit + Testcontainers (backend), React Testing Library (frontend)

**Why:** The app's main risk is a scoring/calculation or concurrency bug, not missing features. Static typing (Java, TypeScript) catches shape/logic errors at compile time; Postgres constraints enforce scoring rules at the schema level as a second line of defense; Spring Security and Testcontainers give mature, well-tested tooling for the role model and the posting lifecycle specifically. While there's more setup/boilerplate than a Python or plain-JS alternative, the correctness matters more than speed for this app.

## Repository Structure

Two independently deployable pieces: **UI repo** (React SPA, talks to the API only via a documented REST contract) and **API repo** (Spring Boot app, owns business logic + Postgres schema). This shape is deployment-platform-agnostic and assumes no specific hosting services.

## Hosting (Separate From This Decision)
 
Hosting platform, account ownership, deployment process, and cost remain an open client-dependent decision per the SLA. This stack doesn't require vendor-specific managed services, so the hosting choice can be made independently later.

## Consequences
 
- Team standardizes on Spring/Java conventions and TypeScript on the frontend going forward.
- Scoring-critical logic should have Testcontainers-backed integration tests before milestone demos.
- API contract between UI and API repos needs to be documented and kept in sync as both evolve.