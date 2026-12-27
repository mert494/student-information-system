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
# One line per owner, grant, role, membership, setting, function body, extension, trigger, event trigger and row-security setting.
# The backup user is written as OWNER. Roles belong to the server, not to the database: a dump does not contain them.
ACCESS=$(cat <<'SQL'
with recursive ns as (select * from pg_namespace where nspname not in ('pg_catalog','information_schema') and nspname !~ '^pg_(toast|temp)'),
who(oid,n) as (select oid,case when rolname=current_user then 'OWNER' else rolname::text end from pg_roles union all select 0,'PUBLIC'),
db as (select * from pg_database where datname=current_database()),
o(kind,name,owner,acl) as (
  select 'database','-',datdba,coalesce(datacl,acldefault('d',datdba)) from db
  union all select 'schema',nspname::text,nspowner,coalesce(nspacl,acldefault('n',nspowner)) from ns
  union all select 'relation',format('%s.%s',ns.nspname,relname),relowner,coalesce(relacl,acldefault(case relkind when 'S' then 's' else 'r' end::"char",relowner)) from pg_class join ns on ns.oid=relnamespace where relkind in ('r','p','v','m','S','f')
  union all select 'column',format('%s.%s.%s',ns.nspname,relname,attname),null,attacl from pg_attribute join pg_class c on c.oid=attrelid join ns on ns.oid=relnamespace where attacl is not null
  union all select 'function',format('%s.%s(%s)',ns.nspname,proname,pg_get_function_identity_arguments(p.oid)),proowner,coalesce(proacl,acldefault('f',proowner)) from pg_proc p join ns on ns.oid=pronamespace
  union all select 'type',format('%s.%s',ns.nspname,typname),typowner,coalesce(typacl,acldefault('T',typowner)) from pg_type t join ns on ns.oid=typnamespace where typtype in ('d','e','r') or (typtype='c' and (select relkind from pg_class where oid=typrelid)='c')
  union all select 'system function',format('%s(%s)',proname,pg_get_function_identity_arguments(p.oid)),null,proacl from pg_proc p left join pg_init_privs i on i.objoid=p.oid and i.classoid='pg_proc'::regclass where pronamespace='pg_catalog'::regnamespace and proacl is not null and proacl is distinct from i.initprivs
  union all select 'system relation',relname::text,null,relacl from pg_class c left join pg_init_privs i on i.objoid=c.oid and i.classoid='pg_class'::regclass and i.objsubid=0 where relnamespace='pg_catalog'::regnamespace and relacl is not null and relacl is distinct from i.initprivs
  union all select 'parameter',parname,null,paracl from pg_parameter_acl
  union all select 'default',format('%s:%s:%s',defaclobjtype,w.n,coalesce(defaclnamespace::regnamespace::text,'-')),null,defaclacl from pg_default_acl join who w on w.oid=defaclrole),
g as (select kind,name,a.grantee,a.privilege_type||case when a.is_grantable then '*' else '' end p from o,aclexplode(o.acl) a),
own(kind,name,owner) as (select kind,name,owner from o where owner is not null union all select 'event trigger',evtname::text,evtowner from pg_event_trigger union all select 'extension',extname::text,extowner from pg_extension),
rr(oid) as (select oid from (select grantee from g union select owner from own union select defaclrole from pg_default_acl) x(oid)
  union select case when m.roleid=rr.oid then m.member else m.roleid end from rr join pg_roles k on k.oid=rr.oid and k.rolname<>current_user and k.rolname !~ '^pg_' join pg_auth_members m on rr.oid in (m.roleid,m.member)),
r as (select * from pg_roles where oid in (select oid from rr) and rolname<>current_user and rolname !~ '^pg_')
select l from (
  select format('owner|%s|%s|%s',kind,name,w.n) from own join who w on w.oid=owner
  union all select format('database|connlimit=%s allowconn=%s template=%s',datconnlimit,datallowconn,datistemplate) from db
  union all select format('acl|%s|%s|%s|%s',kind,name,w.n,string_agg(p,',' order by p collate "C")) from g join who w on w.oid=grantee group by kind,name,w.n
  union all select format('role|%s|login=%s super=%s createdb=%s createrole=%s replication=%s bypassrls=%s inherit=%s connlimit=%s validuntil=%s',rolname,rolcanlogin,rolsuper,rolcreatedb,rolcreaterole,rolreplication,rolbypassrls,rolinherit,rolconnlimit,coalesce(extract(epoch from rolvaliduntil)::text,'-')) from r
  union all select format('member|%s|%s|admin=%s inherit=%s set=%s',a.n,b.n,m.admin_option,m.inherit_option,m.set_option) from pg_auth_members m join who a on a.oid=roleid join who b on b.oid=member where roleid in (select oid from r) or member in (select oid from r)
  union all select format('setting|%s|%s|%s',w.n,case setdatabase when 0 then 'server' else 'database' end,setconfig) from pg_db_role_setting join who w on w.oid=setrole where setdatabase=(select oid from db) or (setdatabase=0 and setrole in (select oid from r))
  union all select format('body|%s.%s(%s)|%s',ns.nspname,proname,pg_get_function_identity_arguments(p.oid),md5(pg_get_functiondef(p.oid))) from (select * from pg_proc where prokind in ('f','p')) p join ns on ns.oid=pronamespace
  union all select format('extension|%s|%s|%s',extname,extversion,extnamespace::regnamespace) from pg_extension
  union all select format('trigger|%s|%s',tgenabled,pg_get_triggerdef(t.oid)) from pg_trigger t join pg_class c on c.oid=tgrelid join ns on ns.oid=relnamespace where not tgisinternal
  union all select format('event-trigger|%s|%s|%s|enabled=%s|%s',evtname,evtevent,evtfoid::regprocedure,evtenabled,evttags) from pg_event_trigger
  union all select format('rls|%s.%s|%s|%s',ns.nspname,relname,relrowsecurity,relforcerowsecurity) from pg_class join ns on ns.oid=relnamespace where relrowsecurity or relforcerowsecurity
  union all select format('policy|%s.%s|%s|%s|%s|%s|%s|%s',schemaname,tablename,policyname,permissive,roles,cmd,qual,with_check) from pg_policies
) x(l) order by l collate "C";
SQL
)
REWRITES=$(dirname "$0")/known_check_rewrites.tsv
# Last gate of a restore: compares the restored database with the trusted manifest, read-only (#110, #113). There is no option to skip it.
trusted(){ python3 -IB "$(dirname "$0")/sis_restore_check.py" "$@"; }
full_read(){ in_pg "$1" pg_restore --file=/dev/null < "$2"; }   # reads all data; --list only reads the header
# Durations use whole milliseconds and shell arithmetic only (F106-1). A system that cannot measure them stops before any work.
now_ms(){ local n; n=$(date +%s%N); [[ $n =~ ^[0-9]{19}$ ]] || die "date +%s%N does not work here, so the duration cannot be measured"; echo "${n:0:13}"; }
took(){ local d=$(( $(now_ms) - $1 )); if [ $d -ge 0 ]; then printf '%d.%03d' $((d/1000)) $((d%1000)); else echo "invalid(clock moved back)"; fi; }

case "${1:-}" in
backup)
  [ $# -ge 3 ] || die "usage: backup <project> <backup-root> [database]"
  T0=$(now_ms); C=$(pg "$2"); ID=$(date -u +%Y%m%dT%H%M%SZ); OUT=$3/$ID; mkdir -p "$3"; [ ! -e "$OUT" ] && [ ! -e "$OUT.partial" ] || die "$OUT exists"
  mkdir "$OUT.partial"; START=$(date -u +%FT%TZ)
  # The dump and the table hashes use one exported snapshot, so they match even while the backend writes.
  docker exec -i -e M="$MANIFEST" -e N="$CONSTRAINTS" -e A="$ACCESS" "$C" bash -s -- "${4:-}" > "$OUT.partial/payload.tar" <<'EOS'
set -euo pipefail
export PGPASSWORD=$POSTGRES_PASSWORD PGHOST=127.0.0.1 PGUSER=$POSTGRES_USER PGDATABASE=${1:-$POSTGRES_DB}
W=$(mktemp -d /tmp/sis-backup.XXXXXX); trap 'r=$?; [ $r = 0 ] || cat "$W/err" >&2 || true; rm -rf "${W:?}"; exit $r' EXIT
coproc S { psql -XAtq -v ON_ERROR_STOP=1 2>"$W/err"; }
echo "set timezone='UTC'; begin isolation level repeatable read read only; select pg_export_snapshot();" >&"${S[1]}"
read -r -u "${S[0]}" SNAP; [ -n "$SNAP" ]
pg_dump -Fc --snapshot="$SNAP" -f "$W/sis.dump"
section(){ printf '%s\n' "$1" "select '#end';" >&"${S[1]}"
  while IFS= read -r -u "${S[0]}" L; do [ "$L" = '#end' ] && break; printf '%s\n' "$L"; done > "$2"; [ "$L" = '#end' ] && [ -s "$2" ]; }
section "$M" "$W/manifest.txt"
section "$N" "$W/constraints.txt"
section "$A" "$W/access.txt"
psql -XAtq -v ON_ERROR_STOP=1 -c "select 'database='||current_database() union all select 'server_version='||current_setting('server_version') union all select 'system_identifier='||system_identifier from pg_control_system() union all select 'flyway_version='||max(version::int) from public.flyway_schema_history where success" > "$W/source.txt"
tar -C "$W" -cf - sis.dump manifest.txt constraints.txt access.txt source.txt
EOS
  tar -C "$OUT.partial" -xf "$OUT.partial/payload.tar"; rm "$OUT.partial/payload.tar"
  full_read "$C" "$OUT.partial/sis.dump" || die "backup is not readable; left as $OUT.partial"
  { echo "started_utc=$START"; echo "finished_utc=$(date -u +%FT%TZ)"; echo "project=$2"; echo "bytes=$(stat -c %s "$OUT.partial/sis.dump")"; cat "$OUT.partial/source.txt"; } > "$OUT.partial/meta.txt"; rm "$OUT.partial/source.txt"
  (cd "$OUT.partial"; sha256sum sis.dump manifest.txt constraints.txt access.txt meta.txt > SHA256SUMS); mv "$OUT.partial" "$OUT"
  echo "OK backup $OUT seconds=$(took "$T0")";;
verify)
  [ $# = 3 ] || die "usage: verify <project> <backup-dir>"
  (cd "$3" && sha256sum -c --quiet SHA256SUMS) || die "checksum mismatch in $3"
  full_read "$(pg "$2")" "$3/sis.dump" || die "dump is not fully readable"; echo "OK verify $3";;
restore)
  [ $# = 4 ] || die "usage: restore <project> <backup-dir> <new-database>"
  [[ $4 =~ ^sis_restore_[a-z0-9_]{1,40}$ ]] || die "target name must start with sis_restore_"
  [ -s "$REWRITES" ] || die "missing $REWRITES"; [ -s "$3/constraints.txt" ] || die "backup has no constraints.txt; it cannot be compared"
  [ -s "$3/access.txt" ] || die "backup has no access.txt; it was made without privileges by an older version of this tool"
  grep -q '^owner|database|' "$3/access.txt" || die "backup has no owners in access.txt; it was made by an older version of this tool"
  trusted sources || die "the trusted check cannot run, so nothing was restored; see SIS_RESTORE_CHECK_ROOT in sis_restore_check.py"
  T0=$(now_ms); bash "$0" verify "$2" "$3"; C=$(pg "$2")
  # The tool never creates a role: a missing or different role is a decision for the operator.
  NEED=$(grep -E '^(role|member)\|' "$3/access.txt" || true); ROLES=$(in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d postgres -c "select rolname from pg_roles")
  GONE=$(sed -n 's/^role|\([^|]*\)|.*/\1/p' <<<"$NEED" | grep -vxFf <(echo "$ROLES") || true); [ -z "$GONE" ] || die "this server has no role named: $GONE; expected: $(grep '^role|' <<<"$NEED")"
  # pg_restore does not set the owner and grants of the database itself.
  DBOWNER=$(sed -n 's/^owner|database|-|//p' "$3/access.txt"); OWNED=(); [ "$DBOWNER" = OWNER ] || OWNED=(--owner="$DBOWNER")
  # Objects owned only by the backup user go to the current user. Otherwise every owner in the dump must exist here under its own name.
  NOOWNER=(); grep '^owner|' "$3/access.txt" | grep -qvE '\|(OWNER|pg_database_owner)$' || NOOWNER=(--no-owner)
  in_pg "$C" createdb --template=template0 --encoding=UTF8 "${OWNED[@]}" "$4" || die "target database exists or cannot be created; nothing was overwritten"
  ident(){ case $1 in PUBLIC) echo public;; OWNER) echo ':"USER"';; *) echo "\"${1//\"/\"\"}\"";; esac; }
  { echo "revoke all on database :\"DBNAME\" from public, $(ident "$DBOWNER");"
    while IFS='|' read -r _ _ _ W PRIVS; do for P in ${PRIVS//,/ }; do O=; [[ $P != *\* ]] || O=' with grant option'; echo "grant ${P%\*} on database :\"DBNAME\" to $(ident "$W")$O;"; done; done < <(grep '^acl|database|' "$3/access.txt")
  } | in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d "$4" || die "database privileges could not be set; do not use $4"
  in_pg "$C" pg_restore -d "$4" --exit-on-error --single-transaction "${NOOWNER[@]}" < "$3/sis.dump" || die "restore failed and was rolled back; $4 is empty and kept"
  diff "$3/manifest.txt" <(printf "set timezone='UTC';\n%s\n" "$MANIFEST" | in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d "$4") || die "restored content differs from the backup manifest"
  diff <(awk -F'\t' 'NR==FNR{if($0!~/^#/&&NF==2)w[$1]=$2;next} {print ($0 in w)?w[$0]:$0}' "$REWRITES" "$3/constraints.txt") <(in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d "$4" <<<"$CONSTRAINTS") || die "a constraint differs from the backup and is not a known rewrite; do not use $4"
  diff "$3/access.txt" <(in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d "$4" <<<"$ACCESS") || die "an owner, privilege, role, function, trigger or other security setting differs from the backup; do not use $4"
  BAD=$(in_pg "$C" psql -XAtq -v ON_ERROR_STOP=1 -d "$4" <<'SQL'
select format('select %L from (select max(%I) m from %I.%I) a,%s s where a.m>s.last_value or (a.m is not null and not s.is_called)',table_schema||'.'||table_name,column_name,table_schema,table_name,pg_get_serial_sequence(format('%I.%I',table_schema,table_name),column_name)) from information_schema.columns where is_identity='YES' and table_schema not in ('pg_catalog','information_schema') \gexec
select 'not validated: '||conname from pg_constraint where not convalidated;
SQL
); [ -z "$BAD" ] || die "identity counter or constraint problem: $BAD"
  trusted database "$C" "$4" "$3/sis.dump" || die "$4 equals the backup, but the backup is not proven to hold the trusted schema; do not use $4"
  echo "OK restore database=$4 tables=$(wc -l < "$3/manifest.txt") constraints=$(wc -l < "$3/constraints.txt") access=$(wc -l < "$3/access.txt") seconds=$(took "$T0")"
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
