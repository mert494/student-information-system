#!/usr/bin/env bash
# SIS backup and restore for a Docker Compose project (S4-14). Run in Linux/WSL.
#   sis_backup.sh backup  <project> <backup-root> [database]
#   sis_backup.sh verify  <project> <backup-dir>
#   sis_backup.sh restore <project> <backup-dir> <new-database>   (name must start with sis_restore_)
#   sis_backup.sh age     <backup-root>                           (exit 1 if the RPO of 24 h is exceeded)
# Never overwrites a database, never deletes a backup, a volume or a container.
# The password stays inside the PostgreSQL container and is never printed.
set -euo pipefail
umask 077
die(){ echo "STOP: $*" >&2; exit 1; }
pg(){ local c; c=$(docker ps -q --filter "label=com.docker.compose.project=$1" --filter label=com.docker.compose.service=postgres)
  [ "$(wc -w <<<"$c")" = 1 ] || die "expected exactly one running postgres container in project $1"; echo "$c"; }
in_pg(){ local c=$1; shift; docker exec -i "$c" bash -c 'export PGPASSWORD=$POSTGRES_PASSWORD PGHOST=127.0.0.1 PGUSER=$POSTGRES_USER; exec "$@"' _ "$@"; }
# One line per table: name, row count, content hash. Works inside any transaction.
MANIFEST=$(cat <<'SQL'
select format('select %L||'' ''||count(*)||'' ''||md5(coalesce(string_agg(t::text,E''\n'' order by t::text collate "C"),'''')) from %I.%I t',schemaname||'.'||tablename,schemaname,tablename) from pg_tables where schemaname not in ('pg_catalog','information_schema') order by schemaname,tablename \gexec
SQL
)
# One line per constraint. After a restore only the exact rewrites in known_check_rewrites.tsv may differ.
CONSTRAINTS=$(cat <<'SQL'
select l from (select format('%s.%s|%s|%s|%s|%s',n.nspname,coalesce(r.relname,'-'),c.conname,c.contype,c.convalidated,replace(pg_get_constraintdef(c.oid),E'\n',' ')) l from pg_constraint c join pg_namespace n on n.oid=c.connamespace left join pg_class r on r.oid=c.conrelid where n.nspname not in ('pg_catalog','information_schema')) x order by l collate "C";
SQL
)
REWRITES=$(dirname "$0")/known_check_rewrites.tsv
full_read(){ in_pg "$1" pg_restore --file=/dev/null < "$2"; }   # reads all data; --list only reads the header

case "${1:-}" in
backup)
  [ $# -ge 3 ] || die "usage: backup <project> <backup-root> [database]"
  C=$(pg "$2"); ID=$(date -u +%Y%m%dT%H%M%SZ); OUT=$3/$ID; mkdir -p "$3"; [ ! -e "$OUT" ] && [ ! -e "$OUT.partial" ] || die "$OUT exists"
  mkdir "$OUT.partial"; START=$(date -u +%FT%TZ); T0=$(date +%s.%N)
  # The dump and the table hashes use one exported snapshot, so they match even while the backend writes.
  docker exec -i -e M="$MANIFEST" -e N="$CONSTRAINTS" "$C" bash -s -- "${4:-}" > "$OUT.partial/payload.tar" <<'EOS'
set -euo pipefail
export PGPASSWORD=$POSTGRES_PASSWORD PGHOST=127.0.0.1 PGUSER=$POSTGRES_USER PGDATABASE=${1:-$POSTGRES_DB}
W=$(mktemp -d /tmp/sis-backup.XXXXXX); trap 'r=$?; [ $r = 0 ] || cat "$W/err" >&2 || true; rm -rf "${W:?}"; exit $r' EXIT
coproc S { psql -XAtq -v ON_ERROR_STOP=1 2>"$W/err"; }
echo "set timezone='UTC'; begin isolation level repeatable read read only; select pg_export_snapshot();" >&"${S[1]}"
read -r -u "${S[0]}" SNAP; [ -n "$SNAP" ]
pg_dump -Fc --no-owner --no-privileges --snapshot="$SNAP" -f "$W/sis.dump"
section(){ printf '%s\n' "$1" "select '#end';" >&"${S[1]}"
  while IFS= read -r -u "${S[0]}" L; do [ "$L" = '#end' ] && break; printf '%s\n' "$L"; done > "$2"; [ "$L" = '#end' ] && [ -s "$2" ]; }
section "$M" "$W/manifest.txt"
section "$N" "$W/constraints.txt"
psql -XAtq -v ON_ERROR_STOP=1 -c "select 'database='||current_database() union all select 'server_version='||current_setting('server_version') union all select 'system_identifier='||system_identifier from pg_control_system() union all select 'flyway_version='||max(version::int) from public.flyway_schema_history where success" > "$W/source.txt"
tar -C "$W" -cf - sis.dump manifest.txt constraints.txt source.txt
EOS
  tar -C "$OUT.partial" -xf "$OUT.partial/payload.tar"; rm "$OUT.partial/payload.tar"
  full_read "$C" "$OUT.partial/sis.dump" || die "backup is not readable; left as $OUT.partial"
  { echo "started_utc=$START"; echo "finished_utc=$(date -u +%FT%TZ)"; echo "project=$2"; echo "bytes=$(stat -c %s "$OUT.partial/sis.dump")"; cat "$OUT.partial/source.txt"; } > "$OUT.partial/meta.txt"; rm "$OUT.partial/source.txt"
  (cd "$OUT.partial"; sha256sum sis.dump manifest.txt constraints.txt meta.txt > SHA256SUMS); mv "$OUT.partial" "$OUT"
  echo "OK backup $OUT seconds=$(echo "$(date +%s.%N)-$T0" | bc)";;
verify)
  [ $# = 3 ] || die "usage: verify <project> <backup-dir>"
  (cd "$3" && sha256sum -c --quiet SHA256SUMS) || die "checksum mismatch in $3"
  full_read "$(pg "$2")" "$3/sis.dump" || die "dump is not fully readable"; echo "OK verify $3";;
restore)
  [ $# = 4 ] || die "usage: restore <project> <backup-dir> <new-database>"
  [[ $4 =~ ^sis_restore_[a-z0-9_]{1,40}$ ]] || die "target name must start with sis_restore_"
  [ -s "$REWRITES" ] || die "missing $REWRITES"; [ -s "$3/constraints.txt" ] || die "backup has no constraints.txt; it cannot be compared"
  T0=$(date +%s.%N); bash "$0" verify "$2" "$3"; C=$(pg "$2")
  in_pg "$C" createdb --template=template0 --encoding=UTF8 "$4" || die "target database exists or cannot be created; nothing was overwritten"
  in_pg "$C" pg_restore -d "$4" --exit-on-error --single-transaction --no-owner --no-privileges < "$3/sis.dump" || die "restore failed and was rolled back; $4 is empty and kept"
  diff "$3/manifest.txt" <(printf "set timezone='UTC';\n%s\n" "$MANIFEST" | in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d "$4") || die "restored content differs from the backup manifest"
  diff <(awk -F'\t' 'NR==FNR{if($0!~/^#/&&NF==2)w[$1]=$2;next} {print ($0 in w)?w[$0]:$0}' "$REWRITES" "$3/constraints.txt") <(in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d "$4" <<<"$CONSTRAINTS") || die "a constraint differs from the backup and is not a known rewrite; do not use $4"
  BAD=$(in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d "$4" <<'SQL'
select format('select %L from (select max(%I) m from %I.%I) a,%s s where a.m>s.last_value or (a.m is not null and not s.is_called)',table_schema||'.'||table_name,column_name,table_schema,table_name,pg_get_serial_sequence(format('%I.%I',table_schema,table_name),column_name)) from information_schema.columns where is_identity='YES' and table_schema not in ('pg_catalog','information_schema') \gexec
select 'not validated: '||conname from pg_constraint where not convalidated;
SQL
); [ -z "$BAD" ] || die "identity counter or constraint problem: $BAD"
  echo "OK restore database=$4 tables=$(wc -l < "$3/manifest.txt") constraints=$(wc -l < "$3/constraints.txt") seconds=$(echo "$(date +%s.%N)-$T0" | bc)"
  echo "NEXT: new SIS_AUTH_JWT_SECRET_BASE64, point the backend to $4, then check /health and an anonymous 401";;
age)
  [ $# = 2 ] || die "usage: age <backup-root>"
  while IFS= read -r d; do
    (cd "$d" && sha256sum -c --quiet SHA256SUMS) >/dev/null 2>&1 || { echo "SKIPPED invalid backup $d"; continue; }
    S=$(( $(date +%s) - $(date -d "$(sed -n 's/^started_utc=//p' "$d/meta.txt")" +%s) )); echo "newest valid backup $d age_seconds=$S"
    [ $S -le 86400 ] || die "RPO exceeded: $S > 86400 seconds"; [ $S -le 43200 ] || echo "WARNING: older than 12 h, take a backup now"; exit 0
  done < <(ls -1d "$2"/*Z 2>/dev/null | sort -r); die "no valid backup in $2";;
*) sed -n '2,8p' "$0"; exit 2;;
esac
