---
name: oracle-db
description: Oracle Database guidance for PayHub's backend. Use when writing or reviewing SQL, Flyway migrations, JDBC or JPA code against Oracle, row locks (SELECT ... FOR UPDATE), transactions, idempotent writes, indexes, execution plans, or grants for payhub_owner and payhub_app.
---

# Oracle Database

Read only the reference for the task at hand.

| Task | Reference |
| --- | --- |
| Transaction boundaries, isolation, savepoints | [transaction-management.md](references/transaction-management.md) |
| Row locks, lock waits, deadlocks, `SKIP LOCKED` | [locking-concurrency.md](references/locking-concurrency.md) |
| Binding, batching and generated keys with JDBC | [jdbc-sql.md](references/jdbc-sql.md) |
| JPA and Hibernate on Oracle | [spring-data-jpa-oracle.md](references/spring-data-jpa-oracle.md) |
| Writes that are safe to retry | [idempotency-patterns.md](references/idempotency-patterns.md) |
| Choosing indexes | [index-strategy.md](references/index-strategy.md) |
| Reading an execution plan | [explain-plan.md](references/explain-plan.md) |
| Least-privilege grants | [privilege-management.md](references/privilege-management.md) |
| Flyway migrations | [schema-migrations.md](references/schema-migrations.md) |
| General SQL style and pitfalls | [sql-best-practices.md](references/sql-best-practices.md) |

The references are generic. Where they differ from `CLAUDE.md`, follow `CLAUDE.md`.
