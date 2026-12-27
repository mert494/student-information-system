#!/usr/bin/env bash
# S4-04 candidate: verify that a Compose project is the approved demo/test target, then run one command under a lock.
#   sis_target_check.sh describe <project>                     prints the values for the inventory (no secrets)
#   sis_target_check.sh run <expected-file> -- <command...>    refuses to run the command on any mismatch
# Read-only towards the database. This is an operational guard outside the application; it does not replace the A2 preflight.
set -euo pipefail
die(){ echo "REFUSED: $*" >&2; exit 1; }
one(){ local c; c=$(docker ps "$1" --filter "label=com.docker.compose.project=$2" --filter "label=com.docker.compose.service=$3"); [ "$(wc -w <<<"$c")" = 1 ] || die "expected exactly one $3 container in $2"; echo "$c"; }
describe(){ local P=$1 C B; C=$(one -q "$P" postgres); B=$(one -aq "$P" backend)
  echo "PROJECT=$P"
  echo "JDBC_URL=$(docker inspect "$B" | jq -r '.[0].Config.Env[]|select(startswith("SPRING_DATASOURCE_URL="))|sub("^[^=]*=";"")')"
  echo "POSTGRES_IMAGE=$(docker inspect "$C" --format '{{.Image}}')"
  echo "POSTGRES_VOLUME=$(docker inspect "$C" --format '{{range .Mounts}}{{.Name}}{{end}}')"
  echo "POSTGRES_HOST_PORTS=$(docker inspect "$C" | jq -c '.[0].HostConfig.PortBindings // {}')"
  docker exec -i "$C" bash -c 'PGPASSWORD=$POSTGRES_PASSWORD exec psql -XAtq -v ON_ERROR_STOP=1 -h 127.0.0.1 -U "$POSTGRES_USER" -d "$1"' _ "$2" <<'SQL'
select 'DATABASE='||current_database();
select 'SYSTEM_IDENTIFIER='||system_identifier from pg_control_system();
select 'SERVER_VERSION='||current_setting('server_version_num');
select 'IN_RECOVERY='||pg_is_in_recovery();
select 'CURRENT_SCHEMA='||current_schema();
select 'SCHEMAS='||string_agg(nspname,',' order by nspname) from pg_namespace where nspname !~ '^pg_' and nspname<>'information_schema';
select 'FLYWAY='||string_agg(version||':'||checksum||':'||success,',' order by installed_rank) from public.flyway_schema_history;
SQL
}
case "${1:-}" in
describe) [ $# = 2 ] || die "usage: describe <project>"; C=$(one -q "$2" postgres); describe "$2" "$(docker exec "$C" printenv POSTGRES_DB)";;
run)
  [ $# -ge 4 ] && [ "$3" = -- ] || die "usage: run <expected-file> -- <command>"; F=$2; shift 3
  get(){ sed -n "s/^$1=//p" "$F"; }; P=$(get PROJECT); [ -n "$P" ] && [ -n "$(get SYSTEM_IDENTIFIER)" ] || die "expected file is incomplete"
  mkdir -p "$HOME/.sis-locks"; exec 9>"$HOME/.sis-locks/$P.lock"; flock -n 9 || die "another operation holds the lock for $P"
  C=$(one -q "$P" postgres); A=$(describe "$P" "$(get DATABASE)") || die "target cannot be read"
  diff <(grep -v '^#' "$F" | sed '/^$/d' | sort) <(sort <<<"$A") >&2 || die "target differs from the approved inventory"
  [[ $(get JDBC_URL) == */"$(get DATABASE)" ]] || die "JDBC URL and database name disagree"
  [ -z "$(docker ps -q --filter "label=com.docker.compose.project=$P" | grep -v "^$C")" ] || die "another container of $P is running; stop backend and frontend first"
  N=$(docker exec -i "$C" bash -c 'PGPASSWORD=$POSTGRES_PASSWORD psql -XAtq -h 127.0.0.1 -U "$POSTGRES_USER" -d "$1" -c "select count(*) from pg_stat_activity where datname=current_database() and pid<>pg_backend_pid()"' _ "$(get DATABASE)")
  [ "$N" = 0 ] || die "$N other session(s) are connected to the target"
  echo "TARGET OK: $P $(get DATABASE) $(get SYSTEM_IDENTIFIER)"; "$@";;
*) sed -n '2,6p' "$0"; exit 2;;
esac
