import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { execute, repositoryRoot } from '../../lib/quality-tools.mjs';
import { requireMaven25 } from '../backend-check.mjs';
import { resolverRetry } from './backend.mjs';

// Maven Central throttles bursts with HTTP 429. Every Backend Verify leg used to resolve its own dependencies, so each
// leg could exhaust the resolver retry window (~12 min) and fail before any test ran. This step resolves every backend
// module's dependencies and build plugins ONCE into the Actions-cached repository that the legs only restore. It runs
// no test, code or quality step and skips nothing: each leg still runs the full `clean verify` online.
export function dependencyArgs(localRepository) {
  const settings = 'pre-push/ci/maven-settings.xml';
  return ['-B', '-ntp', '-s', settings, '-gs', settings, '-Dmaven.repo.local=' + localRepository, ...resolverRetry,
    '-f', 'backend/pom.xml', '-Pci', 'dependency:go-offline'];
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
  const result = await run(mvn, dependencyArgs(localRepository));
  if (result.code !== 0) throw new Error('Backend dependency resolution failed');
  return 0;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    if (process.argv.length > 2) throw new Error('Usage: node pre-push/ci/maven-dependencies.mjs');
    process.exitCode = await resolveDependencies();
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
