import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { dependencyArgs, resolveDependencies } from './maven-dependencies.mjs';
import { resolverRetry } from './backend.mjs';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');

test('dependency warm-up resolves the whole reactor into the external CI repository with the same retry policy', async () => {
  const calls = [];
  const runCommand = async (command, args, options) => {
    calls.push({ command, args, env: options.env });
    return args.includes('-version') ? { code: 0, output: 'Java version: 25.0.5' } : { code: 0, output: '' };
  };
  const ambient = { HOME: '/home/runner', PATH: '/usr/bin', GITHUB_TOKEN: 'must-not-leak', POSTGRES_PASSWORD: 'must-not-leak' };
  assert.equal(await resolveDependencies({ root, ambient, runCommand, log: () => {} }), 0);
  const build = calls.find(call => call.args.includes('dependency:go-offline'));
  assert.ok(build.args.includes('-Dmaven.repo.local=' + path.join('/home/runner', '.m2/repository')));
  for (const flag of resolverRetry) assert.ok(build.args.includes(flag), flag);
  // Whole reactor, CI profile, no module selection and nothing that could skip or replace verification.
  assert.ok(!build.args.includes('-pl') && build.args.includes('-Pci'));
  assert.ok(!build.args.some(arg => /skip|verify|install|deploy/i.test(arg) && !arg.includes('retryHandler')));
  assert.equal(build.env.GITHUB_TOKEN, undefined);
  assert.equal(build.env.POSTGRES_PASSWORD, undefined);
  assert.equal(build.env.MAVEN_SKIP_RC, 'true');
  assert.deepEqual(dependencyArgs('/r').slice(-1), ['dependency:go-offline']);
});

test('dependency warm-up fails loudly on wrong JDK, missing HOME or resolution failure', async () => {
  const ok = async (_command, args) => args.includes('-version') ? { code: 0, output: 'Java version: 25.0.5' } : { code: 1, output: 'HTTP 429' };
  await assert.rejects(resolveDependencies({ root, ambient: { HOME: '/h' }, runCommand: ok, log: () => {} }), /dependency resolution failed/);
  await assert.rejects(resolveDependencies({ root, ambient: {}, runCommand: ok, log: () => {} }), /HOME is required/);
  const oldJdk = async () => ({ code: 0, output: 'Java version: 21.0.1' });
  await assert.rejects(resolveDependencies({ root, ambient: { HOME: '/h' }, runCommand: oldJdk, log: () => {} }), /JDK 25/);
});

test('CI legs restore the shared Maven cache only after the single warm-up job, and the gate still requires them', () => {
  const workflow = fs.readFileSync(path.join(root, '.github/workflows/ci.yml'), 'utf8');
  const job = name => workflow.split(/\n {2}(?=[a-z-]+:\n)/).find(block => block.startsWith(name + ':'));
  const warmUp = job('backend-dependencies'), legs = job('backend'), gate = job('quality-gate');
  assert.match(warmUp, /node pre-push\/ci\/maven-dependencies\.mjs/);
  assert.match(warmUp, /actions\/cache\/save@[0-9a-f]{40} /);
  assert.match(legs, /needs: \[scope, backend-dependencies\]/);
  assert.match(legs, /actions\/cache\/restore@[0-9a-f]{40} /);
  assert.doesNotMatch(legs, /actions\/cache\/save|cache: maven/);
  const key = /key: (ltz-maven-\$\{\{ runner\.os \}\}-\$\{\{ hashFiles\('backend\/\*\*\/pom\.xml'\) \}\})/;
  assert.equal(warmUp.match(key)[1], legs.match(key)[1]);
  assert.match(legs, /node pre-push\/ci\/backend\.mjs --ci --modules "\$MODULES"/);
  assert.match(gate, /needs: \[scope, secrets, node, hooks, backend, frontend, config\]/);
});
