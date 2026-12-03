#!/usr/bin/env bash
set -euo pipefail

ns=budget-nutritionist
k() { k3s kubectl -n "$ns" "$@"; }
sql() {
    local database=$1
    shift
    k exec -i postgres-0 -- psql -X -U postgres -d "$database" -v ON_ERROR_STOP=1 "$@"
}

keycloak() {
    k exec -i deployment/keycloak -- sh -ec '
        umask 077
        config=$(mktemp)
        trap "rm -f \"$config\"" EXIT
        cli=/opt/keycloak/bin/kcadm.sh
        "$cli" config credentials --config "$config" --server http://localhost:8080 \
          --realm master --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD" >/dev/null
        "$cli" "$@" --config "$config"
    ' sh "$@"
}

identifier() { [[ "$1" =~ ^[a-zA-Z0-9_-]{1,64}$ ]]; }

case "${1:-status}" in
    keycloak)
        shift
        keycloak "$@"
        ;;
    status)
        k3s kubectl get nodes
        k3s kubectl get pods -A
        k get pvc
        k3s kubectl get gateways,certificates -A
        free -h
        ;;
    reports)
        if [[ -n "${2:-}" ]]; then
            identifier "$2"
            sql profile_db -x -v "id=$2" <<'SQL'
select * from client_error_reports where report_id = :'id';
SQL
        else
            sql profile_db -c 'select report_id, kind, received_at, app_version, device_model, subject, left(coalesce(comment, message), 200) as text from client_error_reports order by received_at desc limit 25'
        fi
        ;;
    trusted)
        if [[ -z "${2:-}" ]]; then
            sql recipe_db -c 'select user_id, state, requested_at, message from trusted_authors order by state, requested_at'
        else
            action=$2
            user=${3:?Supply the user ID}
            identifier "$user"
            case "$action" in
                approve) state=APPROVED; verb=add-roles ;;
                reject) state=REJECTED; verb=remove-roles ;;
                *) exit 2 ;;
            esac
            [[ "$(sql recipe_db -At -c "select count(*) from trusted_authors where user_id='$user'")" == 1 ]]
            if [[ "$action" == approve ]]; then
                keycloak get roles/ROLE_TRUSTED_AUTHOR -r FitAssistant >/dev/null 2>&1 ||
                    keycloak create roles -r FitAssistant -s name=ROLE_TRUSTED_AUTHOR >/dev/null
            fi
            keycloak "$verb" -r FitAssistant --uid "$user" --rolename ROLE_TRUSTED_AUTHOR
            sql recipe_db -c "update trusted_authors set state='$state', decided_at=now() where user_id='$user'"
        fi
        ;;
    backup)
        job="postgres-manual-$(date +%s)"
        k create job --from=cronjob/postgres-backup "$job"
        k wait --for=condition=complete "job/$job" --timeout=300s
        ;;
    backups)
        ls -lh /var/backups/fitassistant/postgres/
        ;;
    restore)
        file=${2:?Supply a backup basename}
        target=${3:?Supply a libpq service name for an empty recovery instance}
        [[ "$file" =~ ^postgres-[0-9]{8}T[0-9]{6}Z\.sql\.gz$ ]]
        [[ "$target" =~ ^[a-zA-Z0-9_-]+$ ]]
        archive="/var/backups/fitassistant/postgres/$file"
        gzip -t "$archive"
        PGSERVICE="$target" psql -X -At -v ON_ERROR_STOP=1 -c "select count(*) from pg_database where not datistemplate and datname <> 'postgres'" | grep -Fxq 0
        PGSERVICE="$target" psql -X -At -v ON_ERROR_STOP=1 -c "select count(*) from pg_roles where rolname = 'postgres'" | grep -Fxq 0
        gzip -dc "$archive" | PGSERVICE="$target" psql -X -v ON_ERROR_STOP=1
        ;;
    *) printf 'Usage: %s status|reports [id]|trusted [approve|reject id]|backup|backups|restore file recovery-service\n' "$0" >&2; exit 2 ;;
esac
