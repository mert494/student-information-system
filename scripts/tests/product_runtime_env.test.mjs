import test from 'node:test';
import assert from 'node:assert/strict';
import {runtimeEnvironment} from '../product_runtime_env.mjs';

test('ambient target/configuration and JVM overrides cannot reach the owned servers',()=>{
  const ambient={SPRING_APPLICATION_JSON:'untrusted-target',SPRING_CONFIG_LOCATION:'external-file',
    spring_profiles_include:'production',SIS_AUTH_JWT_SECRET_BASE64:'ambient-key',SIS_DEMO_PROVISIONING_ENABLED:'true',
    JAVA_TOOL_OPTIONS:'-Dspring.datasource.url=external',_JAVA_OPTIONS:'override',JDK_JAVA_OPTIONS:'override',NODE_OPTIONS:'preload',PATH:'runtime-path'};
  assert.deepEqual(runtimeEnvironment(ambient),{PATH:'runtime-path'});
  assert.equal(ambient.SPRING_APPLICATION_JSON,'untrusted-target');
});
test('installed runtime selectors and browser cache remain available',()=>{
  const selected={JAVA_HOME:'installed-jdk',PLAYWRIGHT_BROWSERS_PATH:'installed-browser',PATH:'runtime-path'};
  assert.deepEqual(runtimeEnvironment(selected),selected);
});
