// Generate disposable identity material for the isolated WildFly/browser test.
const { generateKeyPairSync, sign } = require('node:crypto');
const { writeFileSync } = require('node:fs');
const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
const encode = value => Buffer.from(JSON.stringify(value)).toString('base64url');
const now = Math.floor(Date.now() / 1000);
const payload = { iss: 'i', sub: 'a', upn: 'a', groups: ['operator'], realm_access: { roles: ['operator'] }, email: 'a@org.test', organization: { org: { id: 'org', domain: 'org.test', displayName: ['Org'] } }, iat: now, exp: now + 3600 };
const unsigned = `${encode({ alg: 'RS256', typ: 'JWT' })}.${encode(payload)}`;
writeFileSync('app-server/build/browser-test-public.pem', publicKey.export({ type: 'spki', format: 'pem' }));
writeFileSync('app-server/build/browser-test-token.txt', `${unsigned}.${sign('RSA-SHA256', Buffer.from(unsigned), privateKey).toString('base64url')}`);
