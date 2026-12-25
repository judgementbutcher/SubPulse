import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

const read = (path) => readFileSync(new URL('../' + path, import.meta.url), 'utf8');

export function releaseVersions() {
  const web = JSON.parse(read('package.json')).version;
  const lock = JSON.parse(read('package-lock.json'));
  const android = read('android/app/build.gradle.kts').match(/^\s*versionName\s*=\s*"([^"]+)"/m)?.[1];
  if (lock.version !== web || lock.packages[''].version !== web) throw new Error('Inconsistent npm lockfile version');
  return { web, android };
}

export function checkTag(tag, includeWeb, { web, android } = releaseVersions()) {
  const stable = /^(?:android-)?v(\d+\.\d+\.\d+)$/.exec(tag);
  if (!stable || stable[1] !== android || (includeWeb && (stable[1] !== web || tag.startsWith('android-')))) {
    throw new Error('Tag must match each component being published');
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const [, , tag, web] = process.argv;
  const versions = releaseVersions();
  if (tag !== 'preview') checkTag(tag, web === 'true', versions);
}
