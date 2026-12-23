// Ambient Spring/JVM flags must never redirect an owned test process to an existing SIS target.
export function runtimeEnvironment(ambient) {
  const overrides=new Set(['JAVA_TOOL_OPTIONS','_JAVA_OPTIONS','JDK_JAVA_OPTIONS','NODE_OPTIONS']);
  return Object.fromEntries(Object.entries(ambient).filter(([key])=>{
    const upper=key.toUpperCase();
    return !upper.startsWith('SPRING_')&&!upper.startsWith('SIS_')&&!overrides.has(upper);
  }));
}
