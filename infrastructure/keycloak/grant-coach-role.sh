#!/usr/bin/env bash
# Выдаёт realm-роль ROLE_COACH пользователю в уже запущенном локальном Keycloak (kind).
# Импорт fitassistant-realm.json не обновляет существующий realm, поэтому роль из seed-файла
# сама в нём не появляется. Учётные данные администратора берутся из окружения пода и не выводятся.
#
# Использование: infrastructure/keycloak/grant-coach-role.sh [username]   (по умолчанию testcoach)
set -euo pipefail

CONTEXT="${KUBE_CONTEXT:-kind-fitassistant-cluster}"
NAMESPACE="${KUBE_NAMESPACE:-budget-nutritionist}"
USERNAME="${1:-testcoach}"

if [[ ! "$USERNAME" =~ ^[A-Za-z0-9._@-]+$ ]]; then
    echo "Недопустимое имя пользователя" >&2
    exit 1
fi

kubectl --context "$CONTEXT" -n "$NAMESPACE" exec deploy/keycloak -- sh -c '
    set -eu
    config=$(mktemp)
    trap "rm -f $config" EXIT
    base="http://localhost:8080${KC_HTTP_RELATIVE_PATH:-}"
    kcadm() { /opt/keycloak/bin/kcadm.sh "$@" --config "$config"; }
    kcadm config credentials --server "${base%/}" --realm master \
        --user "$KEYCLOAK_ADMIN" --password "$KEYCLOAK_ADMIN_PASSWORD" >/dev/null
    kcadm add-roles -r FitAssistant --uusername "$1" --rolename ROLE_COACH
    echo "Realm-роли пользователя $1:"
    kcadm get-roles -r FitAssistant --uusername "$1" --fields name --format csv --noquotes
' grant-coach-role "$USERNAME"
