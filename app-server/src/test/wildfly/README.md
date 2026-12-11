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
POST to `/ra/identity-transaction-test` and require HTTP 200 and all seven `PASS`
lines. The servlet verifies outer rollback preserves the committed reconciliation,
an unrelated email uniqueness conflict rolls back a new organization without a
retry, and two synchronized calls for the same new user and organization converge
after competing inserts. It also checks races for the same new user in an existing
organization and different new users in a new shared organization, and checks that
a persistent optimistic conflict stops after three attempts. It also checks issued-at
ordering and rollback of stale identity changes. PostgreSQL triggers,
sequences and advisory locks synchronize and count the attempts; the database role
must be able to create and drop these objects. The servlet reports individual
failures and returns HTTP 500 if any case fails. Remove the disposable server and
database after use.

### Publication transaction integration

Run from the project root with JDK 21, Node.js 18+ and Docker:

```text
gradlew.bat -I app-server\src\test\wildfly\harness-init.gradle :app-server:war :app-server:compilePublicationTransactionHarness :app-server:stageMigrationWildflyDriver
node app-server\src\test\wildfly\publication-test.cjs
```

The script deploys a separate test WAR with an unauthenticated servlet to a
loopback-bound disposable WildFly 40 and PostgreSQL 17, loads a destructive
fixture and removes its containers, network and staged WAR. Never deploy that
test WAR elsewhere. The servlet uses real CDI services and reviews, checks
committed publication, outer rollback and stale rejection via separate JDBC
readbacks; the script also checks the final state independently with `psql`.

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
* `nl.saxion.e6.recondition.security.human.audience=app-api`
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

The signed tokens include the configured human audience. The checks expect 401
for a token expired one hour ago, a wrong signature or issuer, missing or wrong
audience, and missing `iat`. Equal `iat` tokens are accepted even when their roles
differ; the script checks the persisted role changes. A newer token changes both
role and organization, cannot read or answer the original organization's job,
and makes the older tokens return 401 without reverting the identity. Repeated
use of the newer token is accepted. An administrator in the other organization
can read the job but cannot answer it. A still newer token restores the operator
and original organization for the remaining workflow tests. Database assertions
check the job's original organization and operator remain unchanged throughout.
The expiration margin avoids relying on a particular small clock-skew allowance;
it does not measure that allowance. These are synthetic tokens, not an OIDC login
or refresh test, and do not establish the provider's actual token lifetime or
refreshed claims. Equal timestamps cannot order conflicting claims.

The updated HTTP integration assertions passed on an isolated WildFly 40 and
PostgreSQL 17 deployment. Provider configuration and issuance are outside this harness.

### Deployed workflow preview integration

Run from the project root with JDK 21, Node.js 18+ (including `fetch`) and a
working Docker engine able to pull `postgres:17` and
`quay.io/wildfly/wildfly:40.0.0.Final-jdk21`:

```powershell
.\gradlew.bat ':app-server:war' ':app-server:stageMigrationWildflyDriver'
node 'app-server\src\test\wildfly\preview-test.cjs'
```

The staged driver directory must contain exactly one `postgresql-*.jar`.
The script creates a disposable network, PostgreSQL database and WildFly server,
binds HTTP to loopback, configures a generated JWT verification key and preview
signing key, deploys the production WAR and loads `fixture.sql`. WildFly startup
cleans the database and the fixture is destructive; never point this harness at
an existing database. The script removes its containers, network and local public
key in its `finally` block.

The deployed HTTP checks cover creation and replay, stale history, a tampered
preview token, cross-organization and role denial, an invalid JWT signature, and
an oversized chunked request. They check that replay remains unchanged after a
configuration edit, and compare counts in `job`, `job_workflow_event`,
`job_workflow_rule_answer` and `job_audit_event` before and after preview calls.
These checks passed on WildFly 40 and PostgreSQL 17.

Count comparisons do not prove that existing rows or other operational tables
are unchanged. The harness uses synthetic signed JWTs rather than a real OIDC
provider, and does not verify container-managed rollback when preview creation
fails or exhaustively test authorization and error cases.

### Deployed WildFly container restart retention integration

Run from the project root with JDK 21, Node.js 18+ and Docker:

```powershell
.\gradlew.bat ':app-server:war' ':app-server:stageMigrationWildflyDriver'
node 'app-server\src\test\wildfly\restart-retention-test.cjs'
```

The script deploys the production WAR `ra.war` against a disposable loopback-bound
WildFly 40 and PostgreSQL 17 container pair. It seeds comprehensive operational records
(jobs, workflow events, rule answers, evidence requirements, evidence waivers,
evidence associations, evidence corrections, and audit events), restarts the WildFly
container via `docker restart`, and asserts that:
1. Flyway non-destructive startup migration (`cleanDisabled(true)`) runs without wiping schema or history.
2. All seeded jobs, events, evidence requirements, associations, waivers, and correction chains survive 100% intact.
3. Post-restart datasource pool connectivity and deployment status remain healthy.
The script automatically cleans up its disposable containers and network upon completion.