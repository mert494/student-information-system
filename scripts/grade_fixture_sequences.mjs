// #60/#64 F105-4. Only the eight explicit-ID tables in the disposable Grade fixture.
export const fixtureIdentityTables = Object.freeze([
  'student', 'account', 'instructor', 'department', 'course', 'academic_term', 'course_offering', 'enrollment',
]);

export function readFixtureSequences(sql) {
  return fixtureIdentityTables.map(table => {
    const sequence = sql(`select pg_get_serial_sequence('public.${table}','id');`);
    if (!/^public\.[a-z_]+$/.test(sequence)) throw new Error('Unexpected fixture identity sequence');
    return JSON.parse(sql(`select json_build_object('table','${table}','sequence','${sequence}',
      'maximumId',(select max(id) from public.${table}),'lastValue',last_value,'isCalled',is_called,
      'increment',(select seqincrement from pg_sequence where seqrelid='${sequence}'::regclass)) from ${sequence};`));
  });
}

export function requireConsistentFixtureSequences(rows) {
  if (rows.length !== fixtureIdentityTables.length || rows.some((row, index) =>
    row.table !== fixtureIdentityTables[index] || !Number.isSafeInteger(row.maximumId) || row.maximumId < 1 ||
    !Number.isSafeInteger(row.lastValue) || row.increment !== 1 || row.isCalled !== true || row.lastValue < row.maximumId)) {
    const error = new Error('Synthetic Grade fixture identity counters are behind explicit IDs');
    error.code = 'FIXTURE_IDENTITY_BEHIND'; throw error;
  }
  return rows;
}

export function alignFixtureSequences(sql) {
  for (const table of fixtureIdentityTables) {
    sql(`select setval(pg_get_serial_sequence('public.${table}','id'),(select max(id) from public.${table}),true);`);
  }
  return requireConsistentFixtureSequences(readFixtureSequences(sql));
}
