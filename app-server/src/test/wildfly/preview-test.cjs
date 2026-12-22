// Run only with Docker against resources created by this script. Startup destroys the database.
const { execFileSync, spawnSync } = require('node:child_process');
const { generateKeyPairSync, randomBytes, sign } = require('node:crypto');
const fs = require('node:fs');
const http = require('node:http');
const assert = require('node:assert/strict');
const suffix = randomBytes(6).toString('hex');
const network = 'ra-preview-' + suffix, pg = network + '-pg', wf = network + '-wf';
const publicFile = 'app-server/build/preview-public-' + suffix + '.pem';
const docker = (...args) => execFileSync('docker', args, { encoding: 'utf8' }).trim();
const cli = command => docker('exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=' + command);
const succeeds = args => spawnSync('docker', args, { encoding: 'utf8' }).status === 0;
const sql = query => docker('exec', pg, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', 'ra', '-d', 'ra', '-tAc', query);
async function waitFor(label, predicate) {
  for (let i = 0; i < 120; i++) { if (predicate()) return; await new Promise(resolve => setTimeout(resolve, 1000)); }
  throw Error('Timed out waiting for ' + label);
}
const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
const b64 = value => Buffer.from(JSON.stringify(value)).toString('base64url');
const now = Math.floor(Date.now() / 1000);
const org = (id, domain) => ({ [id]: { id, domain, displayName: [id] } });
function jwt(overrides = {}, key = privateKey) {
  const claims = { iss: 'i', sub: 'a', upn: 'a', aud: 'app-api', groups: ['supervisor'], email: 'a@org.test', organization: org('org', 'org.test'), iat: now - 60, exp: now + 3600, ...overrides };
  const unsigned = b64({ alg: 'RS256', typ: 'JWT' }) + '.' + b64(claims);
  return unsigned + '.' + sign('RSA-SHA256', Buffer.from(unsigned), key).toString('base64url');
}
async function main() {
  let net = false, postgres = false, wildfly = false;
  try {
    const drivers = fs.readdirSync('app-server/build/migration-wildfly/driver').filter(name => /^postgresql-.*\.jar$/.test(name));
    assert.equal(drivers.length, 1);
    fs.writeFileSync(publicFile, publicKey.export({ type: 'spki', format: 'pem' }));
    docker('network', 'create', network); net = true;
    docker('run', '-d', '--name', pg, '--network', network, '-e', 'POSTGRES_USER=ra', '-e', 'POSTGRES_PASSWORD=ra-test', '-e', 'POSTGRES_DB=ra', 'postgres:17'); postgres = true;
    await waitFor('PostgreSQL', () => succeeds(['exec', pg, 'pg_isready', '-U', 'ra', '-d', 'ra']));
    docker('run', '-d', '--name', wf, '--network', network, '-p', '127.0.0.1::8080', 'quay.io/wildfly/wildfly:42.0.1.Final-jdk21', '/opt/jboss/wildfly/bin/standalone.sh', '-b', '0.0.0.0'); wildfly = true;
    await waitFor('WildFly management', () => succeeds(['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=:read-attribute(name=server-state)']));
    docker('cp', 'app-server/build/migration-wildfly/driver/' + drivers[0], wf + ':/tmp/postgresql.jar');
    cli('deploy /tmp/postgresql.jar --name=postgresql.jar');
    cli('/subsystem=datasources/data-source=RA:add(jndi-name=java:jboss/datasources/RA,driver-name=postgresql.jar,connection-url=jdbc:postgresql://' + pg + ':5432/ra,user-name=ra,password=ra-test,enabled=true)');
    docker('cp', publicFile, wf + ':/tmp/preview-public.pem');
    for (const [name, value] of Object.entries({ 'nl.saxion.e6.recondition.security.admins': 'admin@example.test', 'nl.saxion.e6.recondition.security.human.audience': 'app-api', 'mp.jwt.verify.issuer': 'i', 'mp.jwt.verify.publickey.location': 'file:/tmp/preview-public.pem', 'nl.saxion.e6.recondition.preview.signing-key': randomBytes(32).toString('base64') })) cli('/system-property=' + name + ':add(value="' + value + '")');
    docker('cp', 'app-server/build/libs/ra.war', wf + ':/tmp/ra.war');
    cli('deploy /tmp/ra.war --name=ra.war');
    docker('cp', 'app-server/src/test/wildfly/fixture.sql', pg + ':/tmp/fixture.sql');
    docker('exec', pg, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', 'ra', '-d', 'ra', '-f', '/tmp/fixture.sql');
    sql("UPDATE configuration_set SET scope_type = 'ORGANIZATION', organization_id = 101 WHERE id = 101; UPDATE configuration_version SET type_uses_family = false WHERE id = 101; UPDATE configuration_section SET override_mode = 'REPLACE' WHERE id = 101");
    const port = docker('port', wf, '8080/tcp').split(':').pop();
    const base = 'http://127.0.0.1:' + port + '/ra/api/v1';
    async function request(path, body, bearer = jwt()) {
      const response = await fetch(base + path, { method: 'POST', headers: { authorization: 'Bearer ' + bearer, 'content-type': 'application/json' }, ...(body === undefined ? {} : { body: JSON.stringify(body) }) });
      const text = await response.text();
      console.log(path, response.status, text.slice(0, 500));
      return { status: response.status, body: text ? (() => { try { return JSON.parse(text); } catch { return text; } })() : null };
    }
    const createPath = '/device-types/101/workflow-previews', replayPath = '/workflow-previews/replay';
    const counts = () => sql("SELECT (SELECT count(*) FROM job) || '|' || (SELECT count(*) FROM job_workflow_event) || '|' || (SELECT count(*) FROM job_workflow_rule_answer) || '|' || (SELECT count(*) FROM job_audit_event)");
    const before = counts();
    const created = await request(createPath);
    assert.equal(created.status, 200); assert.ok(created.body.token); assert.ok(created.body.state.cursor);
    const token = created.body.token, initial = created.body.state;
    const empty = await request(replayPath, { token, events: [] });
    assert.equal(empty.status, 200); assert.deepEqual(empty.body, initial);
    const event = { type: 'ANSWER', cursor: initial.cursor, outcome: 'PASS' };
    const progressed = await request(replayPath, { token, events: [event] });
    assert.equal(progressed.status, 200); assert.notDeepEqual(progressed.body.cursor, initial.cursor);
    assert.equal((await request(replayPath, { token, events: [event, event] })).status, 400);
    assert.equal((await request(replayPath, { token: token + 'x', events: [] })).status, 400);
    assert.equal((await request(replayPath, { token, events: [] }, jwt({ sub: 'other', email: 'b@other.test', organization: org('other', 'other.test') }))).status, 403);
    assert.equal((await request(createPath, undefined, jwt({ groups: ['operator'] }))).status, 403);
    assert.equal((await request(createPath, undefined, jwt({}, generateKeyPairSync('rsa', { modulusLength: 2048 }).privateKey))).status, 401);
    sql("UPDATE rule SET display_name = 'Changed after preview' WHERE id = 102");
    assert.deepEqual((await request(replayPath, { token, events: [event] })).body, progressed.body);
    assert.equal(counts(), before, 'preview must not create operational records');
    const oversized = await new Promise((resolve, reject) => {
      const req = http.request(base + replayPath, { method: 'POST', headers: { authorization: 'Bearer ' + jwt(), 'content-type': 'application/json', 'transfer-encoding': 'chunked' } }, res => { res.resume(); res.on('end', () => resolve(res.statusCode)); });
      req.on('error', reject); req.write(' '.repeat(1048577)); req.end();
    });
    assert.equal(oversized, 413);
    assert.equal(counts(), before);
    console.log('PASS preview HTTP, authorization, tampering, stale, chunked size, pinned replay and operational isolation');
  } catch (error) {
    if (wildfly) { const logs = spawnSync('docker', ['logs', wf], { encoding: 'utf8' }); console.error(logs.stdout, logs.stderr); }
    throw error;
  } finally {
    if (wildfly) spawnSync('docker', ['rm', '-f', wf]);
    if (postgres) spawnSync('docker', ['rm', '-f', pg]);
    if (net) spawnSync('docker', ['network', 'rm', network]);
    fs.rmSync(publicFile, { force: true });
  }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
