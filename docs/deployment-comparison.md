# Deployment comparison: local, virtual machine, managed container service

PayLink is deployed locally with `docker compose` on a team laptop (see `docs/deployment.md`).
This page compares that with two cloud options for the same stack (application, PostgreSQL, broker).
No prices are quoted: they change, so check the provider's price calculator on the day you decide.

| | Local (compose on a laptop) | Virtual machine (for example an EC2 or Droplet instance running the same compose file) | Managed container service (for example AWS ECS with Fargate, Azure Container Apps, Google Cloud Run) |
|---|---|---|---|
| **Cost** | No cloud bill. Costs a laptop that must stay on, and a teammate's time. | A fixed monthly price for the machine, paid also when nobody uses it. The database runs on the same machine, so no extra service. | Pay for the CPU and memory seconds that run, plus a load balancer and, in practice, a managed PostgreSQL. A managed database is usually the largest part of the bill for a small system. |
| **Scaling** | None. One instance, limited by the laptop. The 100 payments per second target is measured here. | Vertical: a bigger machine, with a restart. Horizontal scaling needs a load balancer and a database outside the VM, which is manual work. | Horizontal and automatic: more instances when the load rises, fewer when it falls. |
| **Risk** | The laptop sleeps, loses network or is taken away: the system is down. No backups unless the team makes them. Good enough for a project demo, not for money. | One machine is a single point of failure. Patching, firewall, disk backups and the Docker upgrade are the team's job. | The provider runs the platform and the database failover. New risks: the bill can grow with traffic, and the team depends on the provider's configuration and limits. |
| **Rollback** | `scripts/rollback.sh`, one step back. | The same script on the VM, or an image tag rollback. | A built-in rollback to the previous revision or task definition. |

## What this means for PayLink as it is now

- The Notifications module keeps its messages in memory (`InMemoryNotificationRepository`). With more
  than one application instance, each instance would have its own list and retries could be lost or
  repeated. Before the managed option, notifications must be stored in the database or on the broker.
- The retry scheduler runs inside the application. With two instances both would retry the same message,
  so it needs a lock or a single worker.
- Flyway migrations run at startup. With several instances starting together, the migration has to be
  safe to run once (Flyway locks the schema, but a long migration still delays all instances).

## Recommendation

Keep the local deployment for the course: it meets the brief and costs nothing. If PayLink moved to
production, choose the managed container service with a managed PostgreSQL, after the in-memory state
above is moved to the database.
