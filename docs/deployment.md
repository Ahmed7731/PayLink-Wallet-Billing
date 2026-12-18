# Pipeline, local deployment and rollback

## What runs on every push

| Step | Tool | Fails the build when |
|---|---|---|
| Lint | `mvn checkstyle:check` | a Checkstyle rule is broken |
| Build, tests, coverage | `mvn verify` (JaCoCo) | a test fails, or line coverage of domain classes is below 70% |
| Coverage in the job summary | `awk` over `jacoco.csv` | never (information only) |
| Image build | `docker build` | the Dockerfile does not build |
| Stack smoke test | `docker compose up`, then `scripts/health-check.sh` | the app is not UP within about 2 minutes |
| Deploy (only on `main`) | `scripts/deploy.sh` on the self-hosted runner | the health check fails, then the rollback runs |

Reports are saved as artifacts of the run: `jacoco-report` (open `index.html`) and `test-reports`.

"Domain logic" for the 70% rule means every class in a package named `domain`, for example
`com.paylink.notifications.domain`. A module that keeps its business rules elsewhere must use a
package named `domain` for them, or the rule in `pom.xml` (`coverage-check`) must be widened.

## Deploy on a team laptop

The job `deploy` needs a self-hosted GitHub Actions runner with the label `paylink-deploy`, on a
laptop that has Docker and Git. One teammate sets it up once:

1. GitHub repository, Settings, Actions, Runners, New self-hosted runner. Choose the laptop's system.
2. Run the commands GitHub shows. When `config` asks for labels, enter `paylink-deploy`.
3. Start it with `./run.sh` (or install it as a service).

Without the runner, the `deploy` job stays queued and nothing is deployed.

You can also deploy by hand from a clone of `main`:

```
scripts/deploy.sh
```

What it does:

1. Saves the running image as `paylink-app:previous`.
2. Runs `docker compose up -d --build`, which builds the new image as `paylink-app:current`.
3. Calls `scripts/health-check.sh`, which asks `http://localhost:8080/actuator/health` until it says UP
   (40 tries, 3 seconds apart).
4. If the check fails, it prints the last log lines of the app and runs `scripts/rollback.sh`.

## Rollback

Automatic: step 4 above. Manual, at any time:

```
scripts/rollback.sh
```

It tags `paylink-app:previous` as `paylink-app:current`, restarts only the `app` service without
building (`docker compose up -d --no-build app`) and checks the health again.

Limits to know:

- Only one step back is kept. A second rollback goes back to the same image.
- The first deployment has nothing to roll back to.
- Database changes (Flyway migrations) are not undone. A migration must stay compatible with the
  previous application version for the rollback to be safe.

## Local demo components

RabbitMQ is documented in ADR 0004. The three HTTP mock billers run inside the app.
The hosted Compose job also runs `python3 scripts/smoke.py` against the disposable stack.
