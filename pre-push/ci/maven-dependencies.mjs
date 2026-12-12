import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { execute, readModules, repositoryRoot } from '../../lib/quality-tools.mjs';
import { requireMaven25 } from '../backend-check.mjs';
import { resolverRetry } from './backend.mjs';

// Maven Central throttles bursts with HTTP 429. Every Backend Verify leg used to resolve its own dependencies, so each
// leg could exhaust the resolver retry window (~12 min) and fail before any test ran. This step fills the Actions-cached
// repository that the legs only restore. It runs no real test, code or quality step and skips nothing: each leg still
// runs the full `clean verify` online.
//
// `dependency:go-offline` resolves declared dependencies and plugins, but NOT what plugins resolve only while running:
// the Surefire JUnit Platform provider and the launcher aligned to the module's JUnit (seen as HTTP 429 on
// surefire-junit-platform), compiler annotationProcessorPaths, the JaCoCo agent and Spring Boot repackage extras.
// So every backend module's real pom.xml is also run up to `package` against a one-class, one-test placeholder source
// set: Maven then resolves exactly what that module's real build resolves at runtime, for any current or future module.
export const probeDirectory = 'backend/target/ci-dependency-probe';
const PARENT = '<relativePath>../../pom.xml</relativePath>';

function settingsArgs(localRepository) {
  const settings = 'pre-push/ci/maven-settings.xml';
  return ['-B', '-ntp', '-s', settings, '-gs', settings, '-Dmaven.repo.local=' + localRepository, ...resolverRetry];
}
export function dependencyArgs(localRepository) {
  return [...settingsArgs(localRepository), '-f', 'backend/pom.xml', '-Pci', 'dependency:go-offline'];
}
export function probeArgs(localRepository) {
  return [...settingsArgs(localRepository), '-f', probeDirectory + '/pom.xml', '-Pci', 'package'];
}

// Copies of the real module poms (same parent, plugins, dependencies and profiles) under backend/target, so the parent's
// ${maven.multiModuleProjectDirectory}/config still resolves to backend/config. Never touches the real modules.
export function writeProbe(root) {
  const probe = path.join(root, probeDirectory);
  fs.rmSync(probe, { recursive: true, force: true });
  const write = (file, text) => { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, text); };
  const modules = readModules(root);
  for (const module of modules) {
    const pom = fs.readFileSync(path.join(root, 'backend', module, 'pom.xml'), 'utf8');
    if (pom.split(PARENT).length !== 2) throw new Error('Unexpected parent declaration in ' + module + '/pom.xml');
    const target = path.join(probe, module);
    const parent = path.relative(target, path.join(root, 'backend/pom.xml')).split(path.sep).join('/');
    write(path.join(target, 'pom.xml'), pom.replace(PARENT, '<relativePath>' + parent + '</relativePath>'));
    write(path.join(target, 'src/main/java/ltzprobe/Probe.java'),
      'package ltzprobe;\n\npublic final class Probe {\n    private Probe() {\n    }\n\n    public static void main(String[] args) {\n        // Placeholder entry point for Spring Boot repackage.\n    }\n}\n');
    write(path.join(target, 'src/test/java/ltzprobe/ProbeTest.java'),
      'package ltzprobe;\n\nimport org.junit.jupiter.api.Test;\n\nclass ProbeTest {\n    @Test\n    void startsTheConfiguredTestProvider() {\n        // Running one test makes Surefire resolve its JUnit Platform provider.\n    }\n}\n');
  }
  write(path.join(probe, 'pom.xml'), '<?xml version="1.0" encoding="UTF-8"?>\n<project xmlns="http://maven.apache.org/POM/4.0.0">\n'
    + '    <modelVersion>4.0.0</modelVersion>\n    <groupId>com.ltz.ci</groupId>\n    <artifactId>ci-dependency-probe</artifactId>\n'
    + '    <version>0.0.1-SNAPSHOT</version>\n    <packaging>pom</packaging>\n    <modules>\n'
    + modules.map(module => '        <module>' + module + '</module>\n').join('') + '    </modules>\n</project>\n');
  return modules;
}

export async function resolveDependencies({ root = repositoryRoot, ambient = process.env, runCommand = execute, log = console.log } = {}) {
  if (!ambient.HOME) throw new Error('HOME is required to locate the shared Maven repository');
  // Same allowlist idea as backend.mjs: no developer or CI secrets reach Maven.
  const env = Object.fromEntries(['PATH', 'Path', 'SystemRoot', 'WINDIR', 'ComSpec', 'TEMP', 'TMP', 'HOME', 'USERPROFILE', 'JAVA_HOME']
    .filter(key => ambient[key]).map(key => [key, ambient[key]]));
  env.MAVEN_SKIP_RC = 'true';
  const run = (cmd, args, cwd = root, capture = false) => runCommand(cmd, args, { cwd, capture, env, log });
  const mvn = process.platform === 'win32' ? 'mvn.cmd' : 'mvn';
  await requireMaven25(run, mvn, root);
  // Must equal backend.mjs --ci (external) so the legs find what is resolved here.
  const localRepository = path.join(ambient.HOME, '.m2/repository');
  if ((await run(mvn, dependencyArgs(localRepository))).code !== 0) throw new Error('Backend dependency resolution failed');
  try {
    writeProbe(root);
    if ((await run(mvn, probeArgs(localRepository))).code !== 0) throw new Error('Backend runtime dependency probe failed');
  } finally {
    fs.rmSync(path.join(root, probeDirectory), { recursive: true, force: true });
  }
  return 0;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    if (process.argv.length > 2) throw new Error('Usage: node pre-push/ci/maven-dependencies.mjs');
    process.exitCode = await resolveDependencies();
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
