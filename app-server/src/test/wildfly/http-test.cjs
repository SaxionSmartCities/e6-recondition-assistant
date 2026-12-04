// Run only against a disposable, loopback-bound WildFly and database; fixture.sql destroys data.
const { generateKeyPairSync, sign } = require('node:crypto');
const { execFileSync } = require('node:child_process');
const { writeFileSync, unlinkSync } = require('node:fs');
const assert = require('node:assert/strict');

const [wildfly, postgres, database, base] = process.argv.slice(2);
if (!wildfly || !postgres || !database || !base || !/^junie_[a-z0-9_]+$/.test(database) || !/^http:\/\/127\.0\.0\.1:\d+\/ra$/.test(base)) throw Error('Arguments: wildfly-container postgres-container disposable-junie_database http://127.0.0.1:port/ra');
const docker = (...args) => execFileSync('docker', args, { stdio: 'inherit' });
const publicKeyFile = 'app-server/build/junie-http-test-public.pem';
const fixture = '/tmp/junie-http-test-fixture.sql';
const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
const b64 = value => Buffer.from(JSON.stringify(value)).toString('base64url');
const now = Math.floor(Date.now() / 1000);
const unsigned = b64({ alg: 'RS256', typ: 'JWT' }) + '.' + b64({ iss: 'i', sub: 'a', upn: 'a', groups: ['operator'], email: 'a@org.test', organization: { org: { id: 'org', domain: 'org.test', displayName: ['Org'] } }, iat: now, exp: now + 3600 });
const token = unsigned + '.' + sign('RSA-SHA256', Buffer.from(unsigned), privateKey).toString('base64url');
async function request(path, method = 'GET', body) {
  const response = await fetch(base + '/api/v1' + path, { method, headers: { authorization: 'Bearer ' + token, 'content-type': 'application/json' }, body: body && JSON.stringify(body) });
  const text = await response.text();
  console.log(method, path, response.status, text);
  return { status: response.status, body: text ? (() => { try { return JSON.parse(text); } catch { return text; } })() : null };
}
(async () => {
  try {
    writeFileSync(publicKeyFile, publicKey.export({ type: 'spki', format: 'pem' }));
    docker('cp', publicKeyFile, wildfly + ':/tmp/junie-test-public.pem');
    docker('exec', wildfly, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=/system-property=nl.saxion.e6.recondition.workflow.api.enabled:write-attribute(name=value,value=false)');
    docker('restart', wildfly);
    let ready = false;
    for (let i = 0; i < 60 && !ready; i++) {
      await new Promise(resolve => setTimeout(resolve, 1000));
      const probe = require('node:child_process').spawnSync('docker', ['exec', wildfly, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=/deployment=ra.war:read-attribute(name=status)'], { encoding: 'utf8' });
      ready = probe.status === 0 && probe.stdout.includes('"OK"');
    }
    assert.ok(ready, 'WildFly deployment did not become ready');
    docker('cp', 'app-server/src/test/wildfly/fixture.sql', postgres + ':' + fixture);
    docker('exec', postgres, 'psql', '-v', 'ON_ERROR_STOP=1', '-U', 'postgres', '-d', database, '-f', fixture);
    const startBody = { deviceTypeId: 101, deviceIdentifier: 'http-test-device', idempotencyToken: 'http-test-token' };
    assert.equal((await request('/workflow-jobs', 'POST', startBody)).status, 404);
    assert.equal((await request('/workflow-jobs')).status, 404);
    docker('exec', wildfly, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=/system-property=nl.saxion.e6.recondition.workflow.api.enabled:write-attribute(name=value,value=true)');
    assert.deepEqual((await request('/workflow-jobs')).body, []);
    const start = await request('/workflow-jobs', 'POST', startBody);
    assert.equal(start.status, 201);
    const id = start.body.jobId;
    const path = '/workflow-jobs/' + id;
    const retry = await request('/workflow-jobs', 'POST', startBody);
    assert.equal(retry.status, 201);
    assert.deepEqual(retry.body, start.body);
    const listed = await request('/workflow-jobs?offset=0&limit=1');
    assert.equal(listed.status, 200);
    assert.equal(listed.body.length, 1);
    assert.equal(listed.body[0].jobId, id);
    assert.equal(listed.body[0].status, 'IN_PROGRESS');
    assert.deepEqual((await request('/workflow-jobs?offset=1&limit=1')).body, []);
    assert.equal((await request('/workflow-jobs?limit=0')).status, 400);
    assert.equal((await request('/workflow-jobs', 'POST', { ...startBody, deviceIdentifier: 'different-device' })).status, 409);
    const reload = await request(path);
    assert.equal(reload.status, 200);
    assert.deepEqual(reload.body, start.body);
    const stale = await request(path + '/answers', 'POST', { revision: start.body.revision + 1, cursor: start.body.cursor, answer: 'PASS' });
    assert.equal(stale.status, 409);
    assert.deepEqual((await request(path)).body, start.body);
    docker('exec', postgres, 'psql', '-v', 'ON_ERROR_STOP=1', '-U', 'postgres', '-d', database, '-c', 'DROP TRIGGER harness_fail_answer ON job_audit_event');
    const success = await request(path + '/answers', 'POST', { revision: start.body.revision, cursor: start.body.cursor, answer: 'PASS' });
    assert.equal(success.status, 200);
    assert.deepEqual((await request(path)).body, success.body);
    assert.deepEqual(success.body.history.map(e => e.type), ['START', 'ANSWER']);
    assert.equal(success.body.history[1].outcomes[0].answer, 'PASS');
    docker('exec', postgres, 'psql', '-v', 'ON_ERROR_STOP=1', '-U', 'postgres', '-d', database, '-c', 'CREATE TRIGGER harness_fail_answer BEFORE INSERT ON job_audit_event FOR EACH ROW EXECUTE FUNCTION harness_fail_answer()');
    const failed = await request(path + '/answers', 'POST', { revision: success.body.revision, cursor: success.body.cursor, answer: 'PASS' });
    assert.equal(failed.status, 500);
    const after = await request(path);
    assert.equal(after.status, 200);
    assert.equal(after.body.lifecycle, 'FAILED');
    assert.deepEqual(after.body.cursor, success.body.cursor);
    assert.deepEqual(after.body.history.map(e => e.type), ['START', 'ANSWER', 'FAILURE']);
    assert.deepEqual(after.body.history[1].outcomes, success.body.history[1].outcomes);
    const counts = execFileSync('docker', ['exec', postgres, 'psql', '-U', 'postgres', '-d', database, '-tAc', 'SELECT count(*) FROM workflow_runtime_outcome']).toString().trim();
    assert.equal(counts, '1');
    docker('exec', postgres, 'psql', '-v', 'ON_ERROR_STOP=1', '-U', 'postgres', '-d', database, '-c', 'DROP TRIGGER harness_fail_answer ON job_audit_event; CREATE CONSTRAINT TRIGGER harness_fail_answer_deferred AFTER INSERT ON job_audit_event DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION harness_fail_answer()');
    const commitStart = await request('/workflow-jobs', 'POST', { ...startBody, deviceIdentifier: 'commit-failure-device', idempotencyToken: 'commit-failure-token' });
    assert.equal(commitStart.status, 201);
    const commitPath = '/workflow-jobs/' + commitStart.body.jobId;
    const commitFailure = await request(commitPath + '/answers', 'POST', { revision: commitStart.body.revision, cursor: commitStart.body.cursor, answer: 'PASS' });
    assert.equal(commitFailure.status, 500);
    const commitReload = await request(commitPath);
    assert.equal(commitReload.status, 200);
    assert.equal(commitReload.body.lifecycle, 'FAILED');
    assert.deepEqual(commitReload.body.cursor, commitStart.body.cursor);
    assert.deepEqual(commitReload.body.history.map(e => e.type), ['START', 'FAILURE']);
    assert.deepEqual(commitReload.body.history.flatMap(e => e.outcomes ?? []), []);
    const finalCounts = execFileSync('docker', ['exec', postgres, 'psql', '-U', 'postgres', '-d', database, '-tAc', 'SELECT count(*) FROM workflow_runtime_outcome']).toString().trim();
    assert.equal(finalCounts, '1');
    console.log('HTTP WORKFLOW PASS');
  } finally {
    try { unlinkSync(publicKeyFile); } catch {}
    try { docker('exec', postgres, 'rm', '-f', fixture); } catch {}
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
