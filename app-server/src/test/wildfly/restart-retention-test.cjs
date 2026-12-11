// Deployed WildFly container restart retention verification test.
// Verifies that database schema, workflow history, evidence requirements, associations,
// waivers, and corrections survive container restarts without data loss.
const { execFileSync, spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const { randomBytes } = require('node:crypto');

const suffix = randomBytes(6).toString('hex');
const network = 'ra-retention-' + suffix;
const pg = network + '-pg';
const wf = network + '-wf';
const stage = path.resolve('app-server/build/migration-wildfly');
const war = path.resolve('app-server/build/libs/ra.war');

const docker = (...args) => execFileSync('docker', args, { encoding: 'utf8' }).trim();
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
const cli = command => docker('exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=' + command);
const query = sql => docker('exec', pg, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', 'ra', '-d', 'ra', '-tAc', sql);
const succeeds = (command, args) => spawnSync(command, args, { encoding: 'utf8' }).status === 0;

async function waitFor(label, predicate, seconds = 120) {
  for (let i = 0; i < seconds; i++) {
    if (predicate()) return;
    await sleep(1000);
  }
  throw Error('Timed out waiting for ' + label);
}

async function main() {
  let networkCreated = false, pgCreated = false, wfCreated = false;
  try {
    assert.ok(fs.existsSync(war), 'ra.war must be built before running this test');
    const drivers = fs.readdirSync(path.join(stage, 'driver')).filter(name => /^postgresql-.*\.jar$/.test(name));
    assert.equal(drivers.length, 1, 'Expected exactly one staged PostgreSQL driver');

    console.log('1. Setting up isolated test containers and network...');
    docker('network', 'create', network); networkCreated = true;
    docker('run', '-d', '--name', pg, '--network', network,
      '-e', 'POSTGRES_USER=ra',
      '-e', 'POSTGRES_PASSWORD=ra-test',
      '-e', 'POSTGRES_DB=ra',
      'postgres:17');
    pgCreated = true;
    await waitFor('PostgreSQL ready', () => succeeds('docker', ['exec', pg, 'pg_isready', '-U', 'ra', '-d', 'ra']));

    docker('run', '-d', '--name', wf, '--network', network,
      '-p', '127.0.0.1::8080',
      'quay.io/wildfly/wildfly:40.0.0.Final-jdk21',
      '/opt/jboss/wildfly/bin/standalone.sh', '-b', '0.0.0.0');
    wfCreated = true;
    await waitFor('WildFly management ready', () =>
      succeeds('docker', ['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=:read-attribute(name=server-state)']));

    console.log('2. Configuring WildFly datasource and deploying ra.war...');
    docker('cp', path.join(stage, 'driver', drivers[0]), wf + ':/tmp/postgresql.jar');
    cli('deploy /tmp/postgresql.jar --name=postgresql.jar');
    cli('/subsystem=datasources/data-source=RA:add(jndi-name=java:jboss/datasources/RA,driver-name=postgresql.jar,connection-url=jdbc:postgresql://' + pg + ':5432/ra,user-name=ra,password=ra-test,enabled=true)');
    cli('/system-property=nl.saxion.e6.recondition.security.admins:add(value="admin@example.test")');

    docker('cp', war, wf + ':/tmp/ra.war');
    cli('deploy /tmp/ra.war --name=ra.war');

    await waitFor('ra.war deployment active', () => {
      const res = spawnSync('docker', ['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=/deployment=ra.war:read-attribute(name=status)'], { encoding: 'utf8' });
      return res.status === 0 && res.stdout.includes('"OK"');
    });

    const flywayVersions = query("SELECT string_agg(version, ',' ORDER BY installed_rank) FROM flyway_schema_history WHERE success AND version IS NOT NULL");
    assert.equal(flywayVersions, '000,001,002,003,004', 'Flyway migrations 000..004 must be applied');
    console.log('   Applied Flyway migrations:', flywayVersions);

    console.log('3. Seeding comprehensive workflow, evidence, waiver, and correction data...');
    const seedSql = `
      INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version)
      VALUES (987651, 'retention-org', 'Retention Org', 'retention.test', 'retention-org', 'ACTIVE', 0);

      INSERT INTO app_user(id, organization_id, email, issuer, subject, status)
      VALUES (987651, 987651, 'operator@retention.test', 'test-issuer', 'sub-987651', 'ACTIVE');

      INSERT INTO user_role(user_id, role_name)
      VALUES (987651, 'operator');

      INSERT INTO device_family(id, display_name, weee_6, weee_10, standard)
      VALUES (987651, 'Retention Family', 'cat-1', 'cat-1', true);

      INSERT INTO device_type(id, device_family, display_name)
      VALUES (987651, 987651, 'Retention Type');

      INSERT INTO device(id, organization_id, identifier, device_type_id)
      VALUES (987651, 987651, 'retention-dev-001', 987651);

      INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by)
      VALUES (987651, '{"formatVersion":3,"sourceConfigurations":[{"id":987651,"versionNumber":1,"status":"PUBLISHED","configurationSet":{"id":987651,"displayName":"RetentionSet","scopeType":"ORGANIZATION"}}],"sections":[]}', 'workflow-snapshot/3', 'retention-checksum', 0, now(), 987651);

      INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, created_at, action_revision)
      VALUES ('1001', 987651, 987651, 987651, 987651, 'IN_PROGRESS', now(), 3);

      INSERT INTO job_workflow_event(id, job_id, event_type)
      VALUES (11, '1001', 'START'),
             (12, '1001', 'ANSWER'),
             (13, '1001', 'ANSWER');

      INSERT INTO job_workflow_rule_answer(event_id, job_id, occurrence_id, rule_id, answer)
      VALUES (12, '1001', 'sec-1', 'rule-1', 'FAIL');

      INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, context, content_type, sha256, expected_revision)
      VALUES ('00000000-0000-0000-0000-000000000010', 987651, 987651, '1001', 'INTAKE', 'image/png', 'sha256-intake-waived', 0),
             ('00000000-0000-0000-0000-000000000020', 987651, 987651, '1001', 'DEFECT', 'image/png', 'sha256-orig', 1),
             ('00000000-0000-0000-0000-000000000021', 987651, 987651, '1001', 'DEFECT', 'image/png', 'sha256-repl', 2);

      INSERT INTO workflow_evidence_requirement(id, job_id, event_id, context, occurrence_id, rule_id, disposition)
      VALUES (101, '1001', 11, 'INTAKE', null, null, null),
             (102, '1001', 12, 'DEFECT', 'sec-1', 'rule-1', null),
             (103, '1001', 13, 'FINAL', null, null, 'COMPLETED');

      INSERT INTO workflow_evidence_waiver(id, requirement_id, actor_id, reason)
      VALUES (101, 101, 987651, 'Camera unavailable during intake');

      INSERT INTO workflow_evidence_association(evidence_id, job_id, event_id, context, occurrence_id, rule_id, disposition)
      VALUES ('00000000-0000-0000-0000-000000000020', '1001', 12, 'DEFECT', 'sec-1', 'rule-1', null),
             ('00000000-0000-0000-0000-000000000021', '1001', 12, 'DEFECT', 'sec-1', 'rule-1', null);

      INSERT INTO workflow_evidence_correction(id, original_evidence_id, previous_id, replacement_evidence_id, actor_id, reason)
      VALUES (101, '00000000-0000-0000-0000-000000000020', null, '00000000-0000-0000-0000-000000000021', 987651, 'Replacement with clearer angle');

      INSERT INTO job_audit_event(job_id, event_id, organization_id, event_type, detail, actor_issuer, actor_subject)
      VALUES ('1001', 'audit-1', 987651, 'WORKFLOW_STARTED', '{"action":"START"}', 'test-issuer', 'sub-987651'),
             ('1001', 'audit-2', 987651, 'EVIDENCE_WAIVED', '{"context":"INTAKE","reason":"Camera unavailable"}', 'test-issuer', 'sub-987651'),
             ('1001', 'audit-3', 987651, 'EVIDENCE_ATTACHED', '{"context":"DEFECT","evidenceId":"00000000-0000-0000-0000-000000000020"}', 'test-issuer', 'sub-987651'),
             ('1001', 'audit-4', 987651, 'EVIDENCE_CORRECTED', '{"original":"00000000-0000-0000-0000-000000000020","replacement":"00000000-0000-0000-0000-000000000021"}', 'test-issuer', 'sub-987651');
    `;
    docker('exec', pg, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', 'ra', '-d', 'ra', '-c', seedSql);

    console.log('4. Verifying pre-restart row counts and states...');
    assert.equal(query("SELECT count(*) FROM job WHERE id = '1001' AND status = 'IN_PROGRESS' AND action_revision = 3"), '1');
    assert.equal(query("SELECT count(*) FROM job_workflow_event WHERE job_id = '1001'"), '3');
    assert.equal(query("SELECT count(*) FROM workflow_evidence_requirement WHERE job_id = '1001'"), '3');
    assert.equal(query("SELECT reason FROM workflow_evidence_waiver WHERE id = 101"), 'Camera unavailable during intake');
    assert.equal(query("SELECT count(*) FROM workflow_evidence_association WHERE job_id = '1001'"), '2');
    assert.equal(query("SELECT reason FROM workflow_evidence_correction WHERE id = 101"), 'Replacement with clearer angle');
    assert.equal(query("SELECT count(*) FROM job_audit_event WHERE job_id = '1001'"), '4');

    console.log('5. Restarting WildFly container (simulating physical server restart)...');
    docker('restart', wf);

    await waitFor('WildFly management after restart', () =>
      succeeds('docker', ['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=:read-attribute(name=server-state)']));

    await waitFor('ra.war redeployment after restart', () => {
      const res = spawnSync('docker', ['exec', wf, '/opt/jboss/wildfly/bin/jboss-cli.sh', '--connect', '--command=/deployment=ra.war:read-attribute(name=status)'], { encoding: 'utf8' });
      return res.status === 0 && res.stdout.includes('"OK"');
    });

    console.log('6. Verifying post-restart data retention across all tables...');
    // Ensure cleanDisabled was respected and migrations were not rerun destructively
    const postRestartFlywayCount = query("SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL");
    assert.equal(postRestartFlywayCount, '5', 'Flyway history must not be wiped on restart');

    // Verify core job state
    assert.equal(query("SELECT count(*) FROM job WHERE id = '1001' AND status = 'IN_PROGRESS' AND action_revision = 3"), '1',
      'Job state and action_revision must survive restart');

    // Verify workflow events
    const eventTypes = query("SELECT string_agg(event_type, ',' ORDER BY id) FROM job_workflow_event WHERE job_id = '1001'");
    assert.equal(eventTypes, 'START,ANSWER,ANSWER', 'Workflow events must be preserved');

    // Verify evidence requirements
    const requirementContexts = query("SELECT string_agg(context, ',' ORDER BY id) FROM workflow_evidence_requirement WHERE job_id = '1001'");
    assert.equal(requirementContexts, 'INTAKE,DEFECT,FINAL', 'Evidence requirements must be preserved');

    // Verify evidence waiver
    const waiverReason = query("SELECT reason FROM workflow_evidence_waiver WHERE id = 101");
    assert.equal(waiverReason, 'Camera unavailable during intake', 'Evidence waiver must survive restart');

    // Verify evidence associations
    const associationCount = query("SELECT count(*) FROM workflow_evidence_association WHERE job_id = '1001'");
    assert.equal(associationCount, '2', 'Evidence associations must survive restart');

    // Verify evidence corrections
    const correctionReason = query("SELECT reason FROM workflow_evidence_correction WHERE id = 101");
    assert.equal(correctionReason, 'Replacement with clearer angle', 'Evidence correction must survive restart');

    const correctionChain = query("SELECT original_evidence_id || '->' || replacement_evidence_id FROM workflow_evidence_correction WHERE id = 101");
    assert.equal(correctionChain, '00000000-0000-0000-0000-000000000020->00000000-0000-0000-0000-000000000021');

    // Verify audit events
    const auditCount = query("SELECT count(*) FROM job_audit_event WHERE job_id = '1001'");
    assert.equal(auditCount, '4', 'Job audit events must survive restart');

    // Verify organization and user
    assert.equal(query("SELECT display_name FROM organization WHERE id = 987651"), 'Retention Org');
    assert.equal(query("SELECT email FROM app_user WHERE id = 987651"), 'operator@retention.test');

    // Verify WildFly datasource pool health post-restart
    const dsHealth = cli('/subsystem=datasources/data-source=RA:test-connection-in-pool');
    assert.ok(dsHealth.includes('"outcome" => "success"'), 'WildFly datasource pool must be connected and healthy');

    console.log('PASS deployed WildFly restart preserves workflow history, evidence requirements, associations, waivers, and corrections');
  } catch (error) {
    if (wfCreated) {
      const logs = spawnSync('docker', ['logs', wf], { encoding: 'utf8' });
      console.error('WildFly logs:', logs.stdout, logs.stderr);
    }
    throw error;
  } finally {
    console.log('7. Cleaning up test containers and network...');
    if (wfCreated) spawnSync('docker', ['rm', '-f', wf]);
    if (pgCreated) spawnSync('docker', ['rm', '-f', pg]);
    if (networkCreated) spawnSync('docker', ['network', 'rm', network]);
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
