### Isolated browser workflow test

This manual test substitutes only `keycloak-js`; all device and workflow requests go to a real WildFly API. The signed token is visible to the browser. Use only a disposable database, a loopback-only server, and a test key; never use real credentials. Application startup cleans the database and `fixture.sql` truncates data.

1. Build the current WAR: `gradlew.bat :app-server:war`. Set up disposable WildFly and PostgreSQL as described in `app-server/src/test/wildfly/README.md` under HTTP API integration, with WildFly exposed at `127.0.0.1:20184`. Use the production WAR, not the servlet test WAR. Set `nl.saxion.e6.recondition.workflow.api.enabled=true` and the other listed JWT and security properties.
2. From the project root run `node app-frontend\src\test\browser\identity.cjs`. Copy `app-server/build/browser-test-public.pem` into the WildFly container at `/tmp/junie-test-public.pem`, then restart WildFly and wait for `ra.war` deployment and Flyway startup to finish. The token expires after one hour; regenerate both key and token and restart WildFly if needed.
3. Copy `app-server/src/test/wildfly/fixture.sql` into the PostgreSQL container and execute it with `psql -v ON_ERROR_STOP=1` against the disposable database, **after** WildFly deployment finishes and before browser requests. Drop the failure trigger for the success path: `DROP TRIGGER harness_fail_answer ON job_audit_event;`.
4. From `app-frontend`, run `node src\test\browser\serve.cjs` and open the localhost URL printed by Vite. Its proxy targets `127.0.0.1:20184`. Search for `Type`, select the fixture device type, enter a device identifier, and start a workflow. Answer `No` to `Check`; verify `Second` appears and remains after Reload workflow. Query `workflow_runtime_outcome`: one `check` / `PASS` row should exist for the job.
5. For the failure path, execute `CREATE TRIGGER harness_fail_answer BEFORE INSERT ON job_audit_event FOR EACH ROW EXECUTE FUNCTION harness_fail_answer();` in PostgreSQL. Answer `No` to `Second`: the UI should show an uncertain server/network error and disable submission. Reload: status should be `FAILED`. In `workflow_runtime_state`, cursor should remain `section:101` / `second`; outcomes should still total one and events should be `START`, `ANSWER`, `FAILURE` for that job.
6. Stop the frontend and remove the disposable containers, network, test image, and generated key/token. Do not remove any unrelated resources.

For refresh, navigation, and stale-state coverage, instead of step 5:

1. After answering `Check`, refresh the browser page itself. Verify the same job remains `IN_PROGRESS` on `Second`, and the database still has the `check` / `PASS` outcome and cursor `second`.
2. Follow `Back to jobs`, then select the job under `My assigned workflow jobs`; verify it opens on `Second`.
3. Open the same job in a second browser tab. Answer `No` to `Second` there and verify `COMPLETED`. Submit the still-visible `Second` answer in the first tab: it should report stale state and disable submission. Reload the workflow and verify `COMPLETED`; the database should contain exactly two outcomes, `check` / `PASS` and `second` / `PASS`.
4. Perform the cleanup in step 6 above.
