import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { scanImages } from './images.mjs';
import { imagesToBuild, buildImages } from './image-build.mjs';

function repository(dockerfiles) {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'ltz-images-'));
  const write = (name, text) => { const file = path.join(root, name); fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, text); };
  write('backend/pom.xml', '<project><modules>' + Object.keys(dockerfiles).map(name => '<module>services/' + name + '</module>').join('') + '</modules></project>');
  for (const [name, text] of Object.entries(dockerfiles)) { write('backend/services/' + name + '/pom.xml', '<project/>'); write('backend/services/' + name + '/Dockerfile', text); }
  return root;
}
const dockerfile = 'FROM maven:3 AS build\nRUN mvn package\nFROM temurin:25-jre\n';
const failure = status => Object.assign(new Error(status), { imageMetadata: { status, high: 1, critical: 0 } });

test('findings block only for images that are shipped; a scanner error always blocks', () => {
  const root = repository({ 'game-service': dockerfile });
  const scanning = (failing, status) => {
    const lines = [];
    const code = scanImages({ root, log: line => lines.push(line), scan: args => { if (args.at(-1) === failing) throw failure(status); return { status: 'CLEAN' }; } });
    return { code, text: lines.join('\n') };
  };
  const build = scanning('maven:3', 'FINDINGS');
  assert.equal(build.code, 0);
  assert.match(build.text, /::warning .*maven:3 .*high=1/);
  assert.equal(scanning('temurin:25-jre', 'FINDINGS').code, 1);
  assert.equal(scanning('maven:3', 'SCANNER_ERROR').code, 1);
  assert.equal(scanning('none', 'CLEAN').code, 0);
});
test('only changed Dockerfiles are built, identical ones once, all variants when .dockerignore changes', () => {
  const root = repository({ 'game-service': dockerfile, 'user-service': dockerfile, 'mail-service': dockerfile + 'USER app\n' });
  const services = files => imagesToBuild(files, root).map(image => image.service);
  assert.deepEqual(services(['backend/services/user-service/src/main/java/A.java', 'frontend/package.json']), []);
  assert.deepEqual(services(['backend/services/user-service/Dockerfile']), ['user-service']);
  assert.deepEqual(services(['backend/services/game-service/Dockerfile', 'backend/services/user-service/Dockerfile']), ['game-service']);
  assert.deepEqual(services(['.dockerignore']), ['game-service', 'mail-service']);
});
test('a failed image build fails the step', () => {
  const images = [{ dockerfile: 'backend/services/game-service/Dockerfile', service: 'game-service' }];
  const calls = [];
  buildImages(images, { log: () => {}, run: (command, args) => { calls.push([command, ...args]); return { status: 0 }; } });
  assert.deepEqual(calls, [['docker', 'build', '-f', images[0].dockerfile, '--build-arg', 'SERVICE_NAME=game-service', '.']]);
  assert.throws(() => buildImages(images, { log: () => {}, run: () => ({ status: 1 }) }), /Image build failed/);
});
