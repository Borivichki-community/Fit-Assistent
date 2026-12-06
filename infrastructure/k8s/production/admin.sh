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
    keycloak-names)
        # Имя и фамилия становятся обязательными в форме регистрации (почта по-прежнему подтверждается письмом).
        current=$(keycloak get users/profile -r FitAssistant)
        updated=$(python3 -c '
import json, sys
profile = json.load(sys.stdin)
for attribute in profile.get("attributes", []):
    if attribute.get("name") in ("firstName", "lastName"):
        attribute["required"] = {"roles": ["user"]}
        attribute.setdefault("permissions", {"view": ["admin", "user"], "edit": ["admin", "user"]})
json.dump(profile, sys.stdout)
' <<<"$current")
        printf "%s" "$updated" | keycloak update users/profile -r FitAssistant -f -
        echo "First and last name are now required at registration."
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
    hide)
        # Снимает карточку с публикации по жалобе: автор по-прежнему видит её у себя.
        kind=${2:?Supply recipe or product}
        card=${3:?Supply the card ID}
        [[ "$card" =~ ^[0-9a-fA-F-]{36}$ ]]
        case "$kind" in
            recipe) database=recipe_db; table=recipes ;;
            product) database=catalog_db; table=products ;;
            *) printf 'Supply recipe or product\n' >&2; exit 2 ;;
        esac
        sql "$database" -v "id=$card" <<SQL
update $table set visibility = 'PRIVATE', version = version + 1 where id = :'id'::uuid;
SQL
        printf 'Hidden %s %s. Cached cards disappear within an hour.\n' "$kind" "$card"
        ;;
    delete-user)
        user=${2:?Supply the user ID}
        [[ "$user" =~ ^[0-9a-fA-F-]{36}$ ]]
        read -rp "Delete account $user and all its data? Type DELETE: " answer
        [[ "$answer" == DELETE ]]
        for database in profile_db diary_db catalog_db recipe_db; do
            sql "$database" -q -v "id=$user" <<'SQL'
select set_config('fit.user', :'id', false);
do $$
declare
    target record;
    remaining int := 4;
begin
    -- Ссылки между таблицами снимаются за несколько проходов.
    while remaining > 0 loop
        for target in
            select c.table_schema, c.table_name, c.column_name from information_schema.columns c
            join information_schema.tables t using (table_schema, table_name)
            where t.table_type = 'BASE TABLE' and c.table_schema not in ('pg_catalog', 'information_schema')
              and c.column_name in ('user_id', 'author_id', 'owner_id', 'coach_id', 'student_id', 'client_id', 'follower_id', 'target_user_id', 'actor_id')
        loop
            begin
                execute format('delete from %I.%I where %I::text = $1', target.table_schema, target.table_name, target.column_name)
                    using current_setting('fit.user');
            exception when foreign_key_violation then null;
            end;
        end loop;
        remaining := remaining - 1;
    end loop;
end $$;
SQL
            printf 'Cleared %s\n' "$database"
        done
        keycloak delete "users/$user" -r FitAssistant
        printf 'Account deleted\n'
        ;;
    ai-keys)
        # Ключи поставщиков ИИ. Ввод не показывается на экране; пустая строка оставляет прежнее значение.
        names=(api-key groq-api-key cloudflare-account-id cloudflare-api-token openrouter-api-key openrouter-daily-limit ollama-url custom-url custom-model custom-api-key llm-daily-limit cloudflare-model groq-model openrouter-model)
        titles=('Gemini API key' 'Groq API key' 'Cloudflare Account ID' 'Cloudflare API token' 'OpenRouter API key' 'OpenRouter daily limit (950 after buying credits)' 'Ollama URL (http://100.x.x.x:11434/v1)' 'Own provider URL' 'Own provider model' 'Own provider API key' 'Daily limit of the whole service' 'Cloudflare model (if the default was withdrawn)' 'Groq model' 'OpenRouter model')
        entries=()
        for i in "${!names[@]}"; do
            read -rsp "${titles[$i]}: " value
            echo
            value=${value//[[:space:]]/}
            [[ -z "$value" ]] || entries+=("${names[$i]}=$value")
        done
        if [[ ${#entries[@]} == 0 ]]; then
            echo 'Nothing entered, nothing changed'
            exit 0
        fi
        k get secret recipe-llm >/dev/null 2>&1 || k create secret generic recipe-llm >/dev/null
        # Значения передаются через stdin, а не в аргументах команды.
        printf '%s\n' "${entries[@]}" |
            python3 -c 'import json, sys; print(json.dumps({"stringData": dict(l.split("=", 1) for l in sys.stdin.read().splitlines())}))' |
            k patch secret recipe-llm --type merge --patch-file /dev/stdin >/dev/null
        k rollout restart deployment/recipe-ai-service
        k rollout status deployment/recipe-ai-service --timeout=300s
        k logs deployment/recipe-ai-service | grep -o 'LLM providers in order: [a-z, ]*' | tail -1 || true
        ;;
    ai-check)
        # По одному запросу каждому поставщику: видно, чей ключ и модель работают.
        python3 "$(dirname "$0")/check_ai.py"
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
    *) printf 'Usage: %s status|reports [id]|trusted [approve|reject id]|hide recipe|product id|delete-user id|backup|backups|restore file recovery-service|ai-keys|ai-check\n' "$0" >&2; exit 2 ;;
esac
