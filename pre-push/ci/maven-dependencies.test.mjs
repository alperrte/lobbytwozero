import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { dependencyArgs, probeArgs, probeDirectory, resolveDependencies, writeProbe } from './maven-dependencies.mjs';
import { resolverRetry } from './backend.mjs';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const modulePom = name => '<project><parent><artifactId>ltz-backend</artifactId><relativePath>../../pom.xml</relativePath></parent>'
  + '<artifactId>' + name + '</artifactId></project>';
function fixture() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'ltz-deps-'));
  const write = (file, text) => { fs.mkdirSync(path.dirname(path.join(dir, file)), { recursive: true }); fs.writeFileSync(path.join(dir, file), text); };
  write('backend/pom.xml', '<modules><module>services/game-service</module><module>services/user-service</module></modules>');
  for (const name of ['game-service', 'user-service']) write('backend/services/' + name + '/pom.xml', modulePom(name));
  return { dir, write };
}

test('dependency warm-up resolves the whole reactor, then every module probe, with the same retry policy and cleans up', async () => {
  const { dir } = fixture();
  const calls = [];
  const runCommand = async (command, args, options) => {
    calls.push({ args, env: options.env, probeExists: fs.existsSync(path.join(dir, probeDirectory, 'pom.xml')) });
    return args.includes('-version') ? { code: 0, output: 'Java version: 25.0.5' } : { code: 0, output: '' };
  };
  const ambient = { HOME: '/home/runner', PATH: '/usr/bin', GITHUB_TOKEN: 'must-not-leak', POSTGRES_PASSWORD: 'must-not-leak' };
  assert.equal(await resolveDependencies({ root: dir, ambient, runCommand, log: () => {} }), 0);
  const [offline, probe] = calls.filter(call => !call.args.includes('-version'));
  assert.deepEqual(offline.args.slice(-1), ['dependency:go-offline']);
  assert.deepEqual(probe.args.slice(-3), ['-f', probeDirectory + '/pom.xml', '-Pci', 'package'].slice(-3));
  assert.ok(probe.probeExists, 'probe must exist while Maven runs');
  for (const call of [offline, probe]) {
    assert.ok(call.args.includes('-Dmaven.repo.local=' + path.join('/home/runner', '.m2/repository')));
    for (const flag of resolverRetry) assert.ok(call.args.includes(flag), flag);
    // Whole reactor, CI profile, and nothing that could skip tests or replace verification.
    assert.ok(!call.args.includes('-pl') && call.args.includes('-Pci'));
    assert.ok(!call.args.some(arg => /skip|verify|install|deploy|-o$|--offline/i.test(arg) && !arg.includes('retryHandler')));
    assert.equal(call.env.GITHUB_TOKEN, undefined);
    assert.equal(call.env.POSTGRES_PASSWORD, undefined);
    assert.equal(call.env.MAVEN_SKIP_RC, 'true');
  }
  assert.equal(fs.existsSync(path.join(dir, probeDirectory)), false, 'probe removed after success');
  assert.deepEqual(dependencyArgs('/r').slice(-1), ['dependency:go-offline']);
  assert.deepEqual(probeArgs('/r').slice(-1), ['package']);
});

test('probe copies every real module pom with only its parent path rewritten, plus one class and one test', () => {
  const { dir } = fixture();
  assert.deepEqual(writeProbe(dir), ['services/game-service', 'services/user-service']);
  const probe = path.join(dir, probeDirectory);
  assert.match(fs.readFileSync(path.join(probe, 'pom.xml'), 'utf8'), /<module>services\/game-service<\/module>\s*<module>services\/user-service<\/module>/);
  for (const name of ['game-service', 'user-service']) {
    const module = path.join(probe, 'services', name);
    const copied = fs.readFileSync(path.join(module, 'pom.xml'), 'utf8');
    assert.equal(copied, modulePom(name).replace('../../pom.xml', '../../../../pom.xml'));
    assert.equal(path.resolve(module, '../../../../pom.xml'), path.join(dir, 'backend/pom.xml'));
    assert.match(fs.readFileSync(path.join(module, 'src/main/java/ltzprobe/Probe.java'), 'utf8'), /public static void main/);
    assert.match(fs.readFileSync(path.join(module, 'src/test/java/ltzprobe/ProbeTest.java'), 'utf8'), /@Test/);
  }
  // Real modules are never written to.
  assert.equal(fs.readFileSync(path.join(dir, 'backend/services/user-service/pom.xml'), 'utf8'), modulePom('user-service'));
});

test('dependency warm-up fails loudly on unexpected parents, wrong JDK, missing HOME or a failed resolution, and still cleans up', async () => {
  const { dir, write } = fixture();
  const java = { code: 0, output: 'Java version: 25.0.5' };
  const failProbe = async (_command, args) => args.includes('-version') ? java : { code: args.includes('package') ? 1 : 0, output: 'HTTP 429' };
  await assert.rejects(resolveDependencies({ root: dir, ambient: { HOME: '/h' }, runCommand: failProbe, log: () => {} }), /runtime dependency probe failed/);
  assert.equal(fs.existsSync(path.join(dir, probeDirectory)), false, 'probe removed after failure');
  const failOffline = async (_command, args) => args.includes('-version') ? java : { code: 1, output: 'HTTP 429' };
  await assert.rejects(resolveDependencies({ root: dir, ambient: { HOME: '/h' }, runCommand: failOffline, log: () => {} }), /dependency resolution failed/);
  await assert.rejects(resolveDependencies({ root: dir, ambient: {}, runCommand: failOffline, log: () => {} }), /HOME is required/);
  await assert.rejects(resolveDependencies({ root: dir, ambient: { HOME: '/h' }, runCommand: async () => ({ code: 0, output: 'Java version: 21.0.1' }), log: () => {} }), /JDK 25/);
  write('backend/services/user-service/pom.xml', '<project><parent><relativePath>../pom.xml</relativePath></parent></project>');
  assert.throws(() => writeProbe(dir), /Unexpected parent declaration in services\/user-service/);
});

test('CI legs restore the v2 Maven cache only after the single warm-up job, and the gate still requires them', () => {
  const workflow = fs.readFileSync(path.join(root, '.github/workflows/ci.yml'), 'utf8');
  const job = name => workflow.split(/\n {2}(?=[a-z-]+:\n)/).find(block => block.startsWith(name + ':'));
  const warmUp = job('backend-dependencies'), legs = job('backend'), gate = job('quality-gate');
  assert.match(warmUp, /node pre-push\/ci\/maven-dependencies\.mjs/);
  assert.match(warmUp, /actions\/cache\/save@[0-9a-f]{40} /);
  assert.match(warmUp, /key: \$\{\{ steps\.maven-cache\.outputs\.cache-primary-key \}\}/);
  assert.match(legs, /needs: \[scope, backend-dependencies\]/);
  assert.match(legs, /actions\/cache\/restore@[0-9a-f]{40} /);
  assert.doesNotMatch(legs, /actions\/cache\/save|cache: maven|ltz-maven-\$\{\{/);
  const key = /key: (ltz-maven-v2-\$\{\{ runner\.os \}\}-\$\{\{ hashFiles\('backend\/\*\*\/pom\.xml'\) \}\})/;
  assert.equal(warmUp.match(key)[1], legs.match(key)[1]);
  assert.match(legs, /node pre-push\/ci\/backend\.mjs --ci --modules "\$MODULES"/);
  assert.match(gate, /needs: \[scope, secrets, node, hooks, backend, frontend, config\]/);
});
