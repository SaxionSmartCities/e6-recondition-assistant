// Run from the repository root; all server resources are disposable.
const { execFileSync, spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const { randomBytes } = require('node:crypto');
const suffix = randomBytes(6).toString('hex');
const network = 'ra-publication-' + suffix, pg = network + '-pg', wf = network + '-wf';
const stage = path.resolve('app-server/build/publication-wildfly');
const war = path.join(stage, 'ra.war');
const jar = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'jar.exe' : 'jar') : 'jar';
const docker = (...args) => execFileSync('docker', args, { encoding: 'utf8' }).trim();
const cli = command => docker('exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=' + command);
const succeeds = args => spawnSync('docker', args, { encoding: 'utf8' }).status === 0;
async function waitFor(label, predicate) {
  for (let i = 0; i < 120; i++) { if (predicate()) return; await new Promise(resolve => setTimeout(resolve, 1000)); }
  throw Error('Timed out waiting for ' + label);
}
async function main() {
  let net = false, postgres = false, wildfly = false;
  try {
    fs.copyFileSync('app-server/build/libs/ra.war', war);
    execFileSync(jar, ['uf', war, '-C', stage, 'WEB-INF/classes']);
    const drivers = fs.readdirSync('app-server/build/migration-wildfly/driver').filter(name => /^postgresql-.*\.jar$/.test(name));
    assert.equal(drivers.length, 1);
    docker('network', 'create', network); net = true;
    docker('run', '-d', '--name', pg, '--network', network, '-e', 'POSTGRES_USER=ra', '-e', 'POSTGRES_PASSWORD=ra-test', '-e', 'POSTGRES_DB=ra', 'postgres:17'); postgres = true;
    await waitFor('PostgreSQL', () => succeeds(['exec', pg, 'pg_isready', '-U', 'ra', '-d', 'ra']));
    docker('run', '-d', '--name', wf, '--network', network, '-p', '127.0.0.1::8080', 'quay.io/wildfly/wildfly:40.0.0.Final-jdk21', '/opt/jboss/wildfly/bin/standalone.sh', '-b', '0.0.0.0'); wildfly = true;
    await waitFor('WildFly management', () => succeeds(['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=:read-attribute(name=server-state)']));
    docker('cp', path.join('app-server/build/migration-wildfly/driver', drivers[0]), wf + ':/tmp/postgresql.jar');
    cli('deploy /tmp/postgresql.jar --name=postgresql.jar');
    cli('/subsystem=datasources/data-source=RA:add(jndi-name=java:jboss/datasources/RA,driver-name=postgresql.jar,connection-url=jdbc:postgresql://' + pg + ':5432/ra,user-name=ra,password=ra-test,enabled=true)');
    cli('/system-property=nl.saxion.e6.recondition.security.admins:add(value=admin@example.test)');
    docker('cp', war, wf + ':/tmp/ra.war');
    cli('deploy /tmp/ra.war --name=ra.war');
    docker('cp', 'app-server/src/test/wildfly/publication-fixture.sql', pg + ':/tmp/fixture.sql');
    docker('exec', pg, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', 'ra', '-d', 'ra', '-f', '/tmp/fixture.sql');
    const port = docker('port', wf, '8080/tcp').split(':').pop();
    const response = await fetch('http://127.0.0.1:' + port + '/ra/publication-transaction-test', { method: 'POST' });
    const body = await response.text();
    console.log(body);
    assert.equal(response.status, 200);
    for (const label of ['genuine review', 'committed publication and retirement', 'forced outer rollback', 'stale rejection']) assert.match(body, new RegExp('PASS ' + label));
    const state = docker('exec', pg, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', 'ra', '-d', 'ra', '-tAc', "SELECT string_agg(id || ':' || status, ',' ORDER BY id) FROM configuration_version WHERE id IN (101,102,103)");
    assert.equal(state, '101:RETIRED,102:PUBLISHED,103:DRAFT');
    console.log('PASS independent PostgreSQL readback ' + state);
  } catch (error) {
    if (wildfly) { const logs = spawnSync('docker', ['logs', wf], { encoding: 'utf8' }); console.error(logs.stdout, logs.stderr); }
    throw error;
  } finally {
    if (wildfly) spawnSync('docker', ['rm', '-f', wf]);
    if (postgres) spawnSync('docker', ['rm', '-f', pg]);
    if (net) spawnSync('docker', ['network', 'rm', network]);
    fs.rmSync(war, { force: true });
  }
}
main().catch(error => { console.error(error); process.exitCode = 1; });