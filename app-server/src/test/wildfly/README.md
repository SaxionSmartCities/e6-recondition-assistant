### Isolated WildFly transaction harness

This is a manual integration harness, not part of the production WAR. It creates a
test identity and exposes an unauthenticated servlet. Never deploy it to a shared
server or expose its port outside localhost. Both application startup (Flyway
clean) and `fixture.sql` destroy data: use a newly created disposable database only.

1. Build the production WAR and compile the test servlet:
   `gradlew.bat :app-server:war -I app-server\src\test\wildfly\harness-init.gradle :app-server:compileWildflyHarness`.
2. Copy `app-server/build/libs/ra.war` to a separate test WAR. Add the compiled
   `WEB-INF/classes/nl/saxion/e6/recondition/testharness/WorkflowHarnessServlet.class`
   from `app-server/build/wildfly-harness` to that copy, preserving its archive path.
3. Configure an isolated WildFly 40/JDK 21 container with the PostgreSQL JDBC
   driver and JTA datasource `java:jboss/datasources/RA` pointing to the new
   database. Supply the required `nl.saxion.e6.recondition.security.admins`
   configuration, bind HTTP to localhost, deploy the test WAR as `ra.war`, and
   wait for deployment and Flyway migrations to finish.
4. Run `fixture.sql` with `psql -v ON_ERROR_STOP=1` against that database.
   POST to `/ra/workflow-test-harness`. A successful response begins `PASS`.
   Independently verify that `job_workflow_event` contains `START` and
   `FAILURE` only, `job_workflow_rule_answer` is empty, and `job_audit_event`
   contains `WORKFLOW_STARTED` and `WORKFLOW_FAILURE` only. The servlet checks
   the injected trigger error, unchanged cursor, and committed `FAILED` state.
  5. Remove the test container, database, and any staged fixture files. Never copy
     the modified WAR over a production deployment.

### Identity reconciliation transaction integration

Use the isolated WildFly and disposable PostgreSQL setup above. For each run,
start with a fresh database so an identity from an earlier run cannot produce a
false positive. Compile with `gradlew.bat -I app-server\src\test\wildfly\harness-init.gradle :app-server:war :app-server:compileIdentityTransactionHarness`,
and add the classes under `app-server/build/identity-wildfly/WEB-INF/classes` to
a separate copy of the WAR. Deploy that copy as `ra.war`; do not load `fixture.sql`.
POST to `/ra/identity-transaction-test` and require HTTP 200 and all six `PASS`
lines. The servlet verifies outer rollback preserves the committed reconciliation,
an unrelated email uniqueness conflict rolls back a new organization without a
retry, and two synchronized calls for the same new user and organization converge
after competing inserts. It also checks races for the same new user in an existing
organization and different new users in a new shared organization, and checks that
a persistent optimistic conflict stops after three attempts. PostgreSQL triggers,
sequences and advisory locks synchronize and count the attempts; the database role
must be able to create and drop these objects. The servlet reports individual
failures and returns HTTP 500 if any case fails. Remove the disposable server and
database after use.

### HTTP API integration

`http-test.cjs` exercises the real REST authentication and CDI transaction chain,
without the servlet. Use Node.js 18+ and Docker, and run from the project root.
It restarts WildFly, whose Flyway startup cleans its database, and then runs
`fixture.sql`: the database and container must be exclusively disposable.

Deploy the unmodified production WAR as a managed deployment named `ra.war` in
an isolated WildFly 40 container, with the PostgreSQL driver and `RA` JTA
datasource pointing to a newly created database named `junie_...`. Bind HTTP
to loopback. Configure these WildFly system properties before running the test:

* `nl.saxion.e6.recondition.security.admins=admin@example.test`
* `mp.jwt.verify.issuer=i`
* `mp.jwt.verify.publickey.location=file:/tmp/junie-test-public.pem`

Avoid deploying the same WAR through both the deployment scanner and management;
this causes a duplicate deployment on restart. Then run:

```text
node app-server\src\test\wildfly\http-test.cjs <wildfly-container> <postgres-container> <junie_database> http://127.0.0.1:<port>/ra
```

The script generates a temporary signing key, checks the workflow API,
list pagination and invalid limits, start, identical idempotent retry, conflicting retry, reload, a stale answer, a
successful answer, and an immediate trigger-injected failure. It also tests a
deferred constraint trigger that fails at transaction commit and expects the
recorder to persist `FAILED` after rollback. It removes its
local public key and staged SQL; remove the disposable container and database
afterward. The public key inside the container disappears with the container.

The HTTP checks also expect 401 for a token expired one hour ago, a token signed
with another RSA key, and a token with a wrong issuer. A second valid token for
the same subject changes its organization and has a five-minute lifetime. The
test alternates it with the original still-valid token: the changed token cannot
read or answer the original organization's job, while the old token can read it.
An administrator in the other organization can read that job but cannot answer it;
the job state remains unchanged. The one-hour expiration margin avoids relying
on a particular small clock-skew allowance; it does not measure that allowance.
These are locally signed synthetic tokens, not an OIDC login or refresh test, and
do not establish the identity provider's actual token lifetime or refreshed claims.

Validation on 2026-12-04: `node --check app-server\src\test\wildfly\http-test.cjs`
passed, and the IDE project build reported success. The HTTP integration script
was not run: Docker was available, but no WildFly/PostgreSQL pair was established
as exclusively disposable for this run. Existing containers were left untouched.
Consequently the new HTTP assertions and real JWT validation remain unverified
until the script is run with the isolated setup above.