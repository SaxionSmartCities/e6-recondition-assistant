const { readFileSync } = require('node:fs');
process.env.VITE_BROWSER_TEST_TOKEN = readFileSync('../app-server/build/browser-test-token.txt', 'utf8');
process.env.BACKEND_PROXY_TARGET = 'http://127.0.0.1:20184';
process.env.VITE_PORT = '23020';
require('vite').createServer({ configFile: 'src/test/browser/vite.config.ts' }).then(server => server.listen()).then(server => server.printUrls());
