#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../../.."
tag=${1:?Supply the Git commit SHA}
[[ "$tag" =~ ^[0-9a-f]{40}$ ]]
exec 9>/run/lock/fitassistant-deploy.lock
flock -w 120 9

production=infrastructure/k8s/production
services=(catalog-price-service diary-service profile-service recipe-ai-service)
images=()
for service in "${services[@]}"; do
    image="$service:$tag"
    if ! docker image inspect "$image" >/dev/null 2>&1; then
        docker build -f infrastructure/docker/Dockerfile.services \
            --build-arg "SERVICES=${services[*]}" --build-arg "SERVICE_NAME=$service" -t "$image" .
    fi
    images+=("$image")
done
docker save "${images[@]}" | k3s ctr images import -

install -d -m 0700 -o 70 -g 70 /var/backups/fitassistant/postgres
gateway_phase=gateway
listeners=$(k3s kubectl -n envoy-gateway-system get gateway main-gateway -o jsonpath='{.spec.listeners[*].protocol}')
if grep -qw HTTPS <<< "$listeners"; then
    gateway_phase=https
fi
for phase in infrastructure apps "$gateway_phase"; do
    python3 "$production/render.py" "$phase" --tag "$tag" | k3s kubectl apply --dry-run=server -f -
done
for phase in infrastructure apps "$gateway_phase"; do
    python3 "$production/render.py" "$phase" --tag "$tag" | k3s kubectl apply -f -
done
for deployment in "${services[@]}" kafka redis-cache redis-state keycloak schema-registry privacy-page; do
    k3s kubectl -n budget-nutritionist rollout status "deployment/$deployment" --timeout=300s
done
k3s kubectl -n budget-nutritionist rollout status statefulset/postgres --timeout=300s
ln -sfnT "$PWD" /root/fitassistant-current

# Аккаунты без подтверждённой почты удаляются через 10 минут (cleanup_unverified.py).
install -m 0644 "$production/fitassistant-unverified.service" "$production/fitassistant-unverified.timer" /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now fitassistant-unverified.timer
