import assert from 'node:assert/strict';
import test from 'node:test';
import { checkTag, releaseVersions } from './release-version.mjs';

test('published components must match the tag and npm metadata must agree', () => {
  const { web, android } = releaseVersions();
  for (const version of [web, android]) assert.match(version, /^\d+\.\d+\.\d+$/);
  const both = { web: '1.3.3', android: '1.3.3' };
  checkTag('v1.3.3', true, both);
  for (const tag of ['v1.3.2', 'v1.3.3-rc1', 'android-v1.3.3', 'main']) assert.throws(() => checkTag(tag, true, both));
});

test('Android-only tags preserve the previous Web version', () => {
  const mobile = { web: '1.2.1', android: '1.3.2' };
  checkTag('v1.3.2', false, mobile);
  checkTag('android-v1.3.2', false, mobile);
  assert.throws(() => checkTag('v1.3.2', true, mobile));
  assert.throws(() => checkTag('android-v1.2.1', false, mobile));
});
