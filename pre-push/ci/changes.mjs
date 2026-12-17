import fs from 'node:fs';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { sha } from './secrets.mjs';
import { readModules, repositoryRoot } from '../../lib/quality-tools.mjs';

// No module depends on another through Maven, but some contract tests compile another service's real sources by
// name (e.g. auth-service token classes). A changed source must also run the modules whose tests compile it.
export function sourceConsumers(owner, file, available, root = repositoryRoot) {
  const sources = owner.split('/')[1] + '/src/main';
  const named = new RegExp('["/]' + path.basename(file, '.java') + '"');
  const compiles = directory => fs.existsSync(directory) && fs.readdirSync(directory, { recursive: true })
    .filter(name => name.endsWith('.java'))
    .some(name => { const text = fs.readFileSync(path.join(directory, name), 'utf8'); return text.includes(sources) && named.test(text); });
  return available.filter(module => module !== owner && compiles(path.join(root, 'backend', module, 'src', 'test')));
}

export function selectScope(files, available = readModules(repositoryRoot)) {
  const scope = { backend: false, frontend: false, config: false, modules: [] };
  const selected = new Set();
  let allBackend = false;
  const policy = /^(?:(?:AGENTS|CLAUDE)\.md|docs\/(?:SECURITY|engineering|folder-structure|web-rules|architecture|database)\.md|docs\/decisions\/|\.github\/|\.mvn\/|pre-push\/|lib\/)/;
  for (const file of files) {
    if (policy.test(file)) {
      Object.assign(scope, { backend: true, frontend: true, config: true });
      allBackend = true;
      continue;
    }
    if (/^(?:docs\/.*\.(?:md|mdx|svg)|README\.md)$/.test(file)) continue;
    const service = file.match(/^backend\/(services\/[a-z][a-z0-9-]*)\/(.*)$/);
    if (service) {
      scope.backend = true;
      if (!available.includes(service[1])) { allBackend = true; scope.config = true; continue; }
      selected.add(service[1]);
      if (/Dockerfile$/.test(file)) scope.config = true;
      // Services call each other over HTTP, so no other module's tests can observe a change except through compiled
      // sources. Only the gateway and a service pom.xml expand to the whole backend.
      if (service[1] === 'services/api-gateway' || service[2] === 'pom.xml') allBackend = true;
      else if (/^src\/main\/java\/.*\.java$/.test(service[2])) {
        for (const consumer of sourceConsumers(service[1], service[2], available)) selected.add(consumer);
      }
    } else if (file.startsWith('backend/')) {
      scope.backend = true; allBackend = true;
    } else if (file.startsWith('frontend/')) scope.frontend = true;
    else if (/^(?:docker-compose.*\.ya?ml|\.dockerignore|postgres\/)/.test(file)) {
      scope.backend = true; scope.config = true; allBackend = true;
    } else {
      Object.assign(scope, { backend: true, frontend: true, config: true });
      allBackend = true;
    }
  }
  scope.modules = allBackend ? [...available] : available.filter(module => selected.has(module));
  return scope;
}
export function gatePassed(scope, results) {
  if (!scope || !['backend', 'frontend', 'config'].every(key => typeof scope[key] === 'boolean')
    || !Array.isArray(scope.modules) || new Set(scope.modules).size !== scope.modules.length
    || scope.modules.some(module => !/^services\/[a-z][a-z0-9-]*$/.test(module))
    || (scope.backend ? scope.modules.length === 0 : scope.modules.length !== 0)) return false;
  return ['scope', 'secrets', 'node', 'hooks'].every(key => results[key] === 'success')
    && ['backend', 'frontend', 'config'].every(key => scope[key] ? results[key] === 'success' : ['success', 'skipped'].includes(results[key]));
}
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    if (process.argv[2] === 'gate') {
      const scope = JSON.parse(process.env.SCOPE_JSON);
      const results = JSON.parse(process.env.JOB_RESULTS);
      if (!gatePassed(scope, results)) throw new Error('Required job failed, cancelled, missing or unexpectedly skipped');
      console.log('Quality Gate: PASS');
    } else {
      const [base, head] = process.argv.slice(2);
      if (!sha(base) || !sha(head)) throw new Error('Full commit SHAs required');
      const diff = spawnSync('git', ['diff', '--name-only', '--no-renames', '-z', base, head, '--'], { encoding: 'utf8', maxBuffer: 8 * 1024 * 1024 });
      if (diff.status !== 0) throw new Error('Cannot determine changed files');
      const scope = selectScope(diff.stdout.split('\0').filter(Boolean));
      const lines = Object.entries(scope).map(([key, value]) => key + '=' + value);
      lines.push('json=' + JSON.stringify(scope));
      if (!process.env.GITHUB_OUTPUT) throw new Error('GITHUB_OUTPUT required');
      fs.appendFileSync(process.env.GITHUB_OUTPUT, lines.join('\n') + '\n');
      console.log('Selected scope: ' + JSON.stringify(scope));
    }
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
