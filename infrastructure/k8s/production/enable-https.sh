#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
exec 9>/run/lock/fitassistant-deploy.lock
flock -w 120 9

expected_ip=85.132.34.71
hosts=(fit-assistent.ru auth.fit-assistent.ru api.fit-assistent.ru)
for host in "${hosts[@]}"; do
    addresses=$( { getent ahostsv4 "$host" || true; } | awk '{print $1}' | sort -u)
    if [[ "$addresses" != "$expected_ip" ]]; then
        printf 'TLS deferred: %s must resolve to %s\n' "$host" "$expected_ip" >&2
        exit 1
    fi
done

k3s kubectl apply --dry-run=server -f upstream-tls.json
k3s kubectl apply -f upstream-tls.json
k3s kubectl -n envoy-gateway-system wait certificate/fitassistant-upstream-ca certificate/fitassistant-upstream --for=condition=Ready --timeout=300s
python3 render.py https | k3s kubectl apply --dry-run=server -f -
python3 render.py https | k3s kubectl apply -f -
curl --fail --silent --show-error --retry 4 --retry-all-errors --retry-delay 2 \
    --connect-timeout 10 --max-time 20 -o /dev/null \
    -w 'Privacy page HTTP %{http_code}\n' https://fit-assistent.ru/
curl --fail --silent --show-error --connect-timeout 10 --max-time 20 -o /dev/null \
    -w 'Keycloak OIDC HTTP %{http_code}\n' \
    https://auth.fit-assistent.ru/realms/FitAssistant/.well-known/openid-configuration
curl --silent --show-error --connect-timeout 10 --max-time 20 -o /dev/null \
    -w 'API HTTPS HTTP %{http_code}\n' https://api.fit-assistent.ru/
k3s kubectl -n budget-nutritionist delete httproute privacy-http --ignore-not-found
k3s kubectl -n budget-nutritionist delete httproute,securitypolicy -l fitassistant.ru/temporary=ip-access
