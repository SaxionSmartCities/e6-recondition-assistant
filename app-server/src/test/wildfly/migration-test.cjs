// Run from the repository root after building the WAR and staging the harness and driver.
// All containers, the network and the database are created exclusively for this run.
const { execFileSync, spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const { randomBytes } = require('node:crypto');

const suffix = randomBytes(6).toString('hex');
const network = 'ra-migration-' + suffix;
const pg = network + '-pg';
const wf = network + '-wf';
const stage = path.resolve('app-server/build/migration-wildfly');
const war = path.join(stage, 'ra.war');
const jar = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'jar.exe' : 'jar') : 'jar';
const docker = (...args) => execFileSync('docker', args, { encoding: 'utf8' }).trim();
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
const cli = command => docker('exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=' + command);
const query = sql => docker('exec', pg, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', 'ra', '-d', 'ra', '-tAc', sql);
async function waitFor(label, predicate, seconds = 120) {
  for (let i = 0; i < seconds; i++) {
    if (predicate()) return;
    await sleep(1000);
  }
  throw Error('Timed out waiting for ' + label);
}
const succeeds = (command, args) => spawnSync(command, args, { encoding: 'utf8' }).status === 0;
async function main() {
  let networkCreated = false, pgCreated = false, wfCreated = false;
  try {
    fs.copyFileSync('app-server/build/libs/ra.war', war);
    execFileSync(jar, ['uf', war, '-C', stage, 'WEB-INF/classes']);
    const drivers = fs.readdirSync(path.join(stage, 'driver')).filter(name => /^postgresql-.*\.jar$/.test(name));
    assert.equal(drivers.length, 1, 'Expected exactly one staged PostgreSQL driver');
    docker('network', 'create', network); networkCreated = true;
    docker('run', '-d', '--name', pg, '--network', network, '-e', 'POSTGRES_USER=ra', '-e', 'POSTGRES_PASSWORD=ra-test', '-e', 'POSTGRES_DB=ra', 'postgres:17'); pgCreated = true;
    await waitFor('PostgreSQL', () => succeeds('docker', ['exec', pg, 'pg_isready', '-U', 'ra', '-d', 'ra']));
    docker('run', '-d', '--name', wf, '--network', network, '-p', '127.0.0.1::8080', 'quay.io/wildfly/wildfly:42.0.1.Final-jdk21', '/opt/jboss/wildfly/bin/standalone.sh', '-b', '0.0.0.0'); wfCreated = true;
    await waitFor('WildFly management', () => succeeds('docker', ['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=:read-attribute(name=server-state)']));
    docker('cp', path.join(stage, 'driver', drivers[0]), wf + ':/tmp/postgresql.jar');
    cli('deploy /tmp/postgresql.jar --name=postgresql.jar');
    cli('/subsystem=datasources/data-source=RA:add(jndi-name=java:jboss/datasources/RA,driver-name=postgresql.jar,connection-url=jdbc:postgresql://' + pg + ':5432/ra,user-name=ra,password=ra-test,enabled=true)');
    cli('/system-property=nl.saxion.e6.recondition.security.admins:add(value=admin@example.test)');
    docker('cp', war, wf + ':/tmp/ra.war');
    cli('deploy /tmp/ra.war --name=ra.war');
    assert.equal(query("SELECT string_agg(version, ',' ORDER BY installed_rank) FROM flyway_schema_history WHERE success AND version IS NOT NULL"), '000,001,002,003');
    assert.equal(query('SELECT count(*) FROM device_type'), '302');
    query('CREATE TABLE harness_parent(id integer PRIMARY KEY); CREATE TABLE harness_child(id integer PRIMARY KEY, parent_id integer REFERENCES harness_parent(id))');
    const port = docker('port', wf, '8080/tcp').match(/:(\d+)$/)[1];
    for (const action of ['commit', 'rollback']) {
      const response = await fetch('http://127.0.0.1:' + port + '/ra/migration-test-harness?action=' + action, { method: 'POST' });
      assert.equal(response.status, 200, await response.text());
    }
    assert.equal(query('SELECT (SELECT count(*) FROM harness_parent) || \',\' || (SELECT count(*) FROM harness_child) || \',\' || (SELECT count(*) FROM harness_parent WHERE id=2)'), '1,1,0');
    docker('restart', wf);
    await waitFor('redeployment after restart', () => {
      const result = spawnSync('docker', ['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=/deployment=ra.war:read-attribute(name=status)'], { encoding: 'utf8' });
      return result.status === 0 && result.stdout.includes('"OK"');
    });
    assert.equal(query("SELECT to_regclass('public.harness_parent') IS NOT NULL"), 't');
    assert.equal(query('SELECT count(*) FROM device_type'), '302');
    assert.equal(query('SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL'), '4');
    console.log('PASS packaged migrations, JTA commit/rollback, restart retention and reseed');

    cli('undeploy ra.war');
    const migration = path.join(stage, 'WEB-INF/classes/db/migration');
    fs.mkdirSync(migration, { recursive: true });
    fs.writeFileSync(path.join(migration, 'V005__harness_failure.sql'), "SELECT nonexistent_harness_function();\n");
    execFileSync(jar, ['uf', war, '-C', stage, 'WEB-INF/classes/db/migration/V005__harness_failure.sql']);
    docker('cp', war, wf + ':/tmp/ra-failure.war');
    const previousLogs = docker('logs', wf);
    const failed = spawnSync('docker', ['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=deploy /tmp/ra-failure.war --name=ra-failure.war'], { encoding: 'utf8' });
    assert.notEqual(failed.status, 0, 'Injected migration should fail deployment');
    const logs = docker('logs', wf);
    const failureLogs = logs.slice(previousLogs.length);
    assert.match(failureLogs, /nonexistent_harness_function|V005__harness_failure/);
    // The failed deployment must never reach Hibernate's persistence-unit bootstrap.
    assert.doesNotMatch(failureLogs, /HHH000204: Processing PersistenceUnitInfo/);
    console.log('PASS injected migration failure prevented deployment and JPA bootstrap');
  } catch (error) {
    if (wfCreated) {
      const logs = spawnSync('docker', ['logs', wf], { encoding: 'utf8' });
      console.error('WildFly logs:', logs.stdout, logs.stderr);
    }
    throw error;
  } finally {
    if (wfCreated) spawnSync('docker', ['rm', '-f', wf]);
    if (pgCreated) spawnSync('docker', ['rm', '-f', pg]);
    if (networkCreated) spawnSync('docker', ['network', 'rm', network]);
    fs.rmSync(path.join(stage, 'WEB-INF/classes/db/migration/V005__harness_failure.sql'), { force: true });
    fs.rmSync(war, { force: true });
  }
}
main().catch(error => { console.error(error); process.exitCode = 1; });