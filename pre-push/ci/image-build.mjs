import fs from 'node:fs';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { sha } from './secrets.mjs';
import { readModules, repositoryRoot } from '../../lib/quality-tools.mjs';

// Maven Verify never runs a Dockerfile, so a changed one (or .dockerignore) is built here. Each image downloads its
// Maven dependencies from scratch, therefore identical Dockerfiles are built once; service sources are already verified.
export function imagesToBuild(files, root = repositoryRoot) {
  const variants = new Map();
  for (const module of readModules(root)) {
    const dockerfile = 'backend/' + module + '/Dockerfile';
    if (!files.includes('.dockerignore') && !files.includes(dockerfile)) continue;
    const content = fs.readFileSync(path.join(root, dockerfile), 'utf8');
    if (!variants.has(content)) variants.set(content, { dockerfile, service: module.split('/')[1] });
  }
  return [...variants.values()];
}
export function buildImages(images, { root = repositoryRoot, run = spawnSync, log = console.log } = {}) {
  if (!images.length) log('No Dockerfile or .dockerignore change; no image to build.');
  for (const { dockerfile, service } of images) {
    log('Building ' + dockerfile);
    const result = run('docker', ['build', '-f', dockerfile, '--build-arg', 'SERVICE_NAME=' + service, '.'], { cwd: root, stdio: 'inherit' });
    if (result.error || result.status !== 0) throw new Error('Image build failed: ' + dockerfile);
  }
}
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    const [base, head] = process.argv.slice(2);
    if (!sha(base) || !sha(head)) throw new Error('Full commit SHAs required');
    const diff = spawnSync('git', ['diff', '--name-only', '--no-renames', '-z', base, head, '--'], { encoding: 'utf8', maxBuffer: 8 * 1024 * 1024 });
    if (diff.status !== 0) throw new Error('Cannot determine changed files');
    buildImages(imagesToBuild(diff.stdout.split('\0').filter(Boolean)));
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
