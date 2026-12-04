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
   Independently verify that `workflow_runtime_event` contains `START` and
   `FAILURE` only, `workflow_runtime_outcome` is empty, and `job_audit_event`
   contains `WORKFLOW_STARTED` and `WORKFLOW_FAILURE` only. The servlet checks
   the injected trigger error, unchanged cursor, and committed `FAILED` state.
 5. Remove the test container, database, and any staged fixture files. Never copy
    the modified WAR over a production deployment.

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
* `nl.saxion.e6.recondition.workflow.api.enabled=false`
* `mp.jwt.verify.issuer=i`
* `mp.jwt.verify.publickey.location=file:/tmp/junie-test-public.pem`

Avoid deploying the same WAR through both the deployment scanner and management;
this causes a duplicate deployment on restart. Then run:

```text
node app-server\src\test\wildfly\http-test.cjs <wildfly-container> <postgres-container> <junie_database> http://127.0.0.1:<port>/ra
```

The script generates a temporary signing key, checks disabled and enabled APIs,
list pagination and invalid limits, start, identical idempotent retry, conflicting retry, reload, a stale answer, a
successful answer, and an immediate trigger-injected failure. It also tests a
deferred constraint trigger that fails at transaction commit and expects the
recorder to persist `FAILED` after rollback. It removes its
local public key and staged SQL; remove the disposable container and database
afterward. The public key inside the container disappears with the container.