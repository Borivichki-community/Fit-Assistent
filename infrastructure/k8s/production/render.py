"""Render the k3s deployment from the shared Kubernetes and Compose manifests."""

import argparse
import hashlib
import json
from pathlib import Path

import yaml


BASE = Path(__file__).resolve().parents[1]
APP_NS = "budget-nutritionist"
EDGE_NS = "envoy-gateway-system"
DOMAIN = "fit-assistent.ru"
AUTH = f"auth.{DOMAIN}"
API = f"api.{DOMAIN}"
APPS = ("profile-service", "catalog-price-service", "diary-service", "recipe-ai-service")


def resource(kind, name, namespace=APP_NS, version="v1", **fields):
    return {
        "apiVersion": version, "kind": kind,
        "metadata": {"name": name, "namespace": namespace}, **fields,
    }


def env(name, value):
    return {"name": name, "value": value}


def secret_env(name, secret, key):
    return {"name": name, "valueFrom": {"secretKeyRef": {"name": secret, "key": key}}}


def claim(name, size):
    return resource("PersistentVolumeClaim", name, spec={
        "storageClassName": "local-path", "accessModes": ["ReadWriteOnce"],
        "resources": {"requests": {"storage": size}},
    })


def persist(pod, volume, claim_name):
    volumes = pod.setdefault("volumes", [])
    volumes[:] = [entry for entry in volumes if entry["name"] != volume]
    volumes.append({"name": volume, "persistentVolumeClaim": {"claimName": claim_name}})


def kubernetes_base(tag, infrastructure_only):
    paths = (sorted((BASE / "infra").glob("*.yaml")) if infrastructure_only else
             [path for name in APPS for path in sorted((BASE / "apps" / name).glob("*.yaml"))])
    for path in paths:
        for obj in yaml.safe_load_all(path.read_text(encoding="utf-8")):
            kind = obj["kind"]
            name = obj["metadata"]["name"]
            if kind == "Secret":
                continue
            if kind == "ConfigMap" and name == "keycloak-realm-config":
                continue
            if kind == "ConfigMap" and name.endswith("-service-config"):
                data = obj["data"]
                data.pop("DB_PASSWORD", None)
                data.pop("DB_USERNAME", None)
                data.update(SPRING_PROFILES_ACTIVE="prod", LIQUIBASE_ENABLED="true")
                if name in ("profile-service-config", "catalog-price-service-config"):
                    data.update(KAFKA_BOOTSTRAP_SERVERS="kafka:9092",
                                SCHEMA_REGISTRY_URL="http://schema-registry:8081")
            if kind in ("Deployment", "StatefulSet"):
                pod = obj["spec"]["template"]["spec"]
                container = pod["containers"][0]
                if name in APPS:
                    container.update(image=f"{name}:{tag}", imagePullPolicy="Never")
                    settings = container.get("env", [])
                    db_prefix = "SPRING_DATASOURCE" if name == "catalog-price-service" else "DB"
                    db_env = {f"{db_prefix}_USERNAME": "POSTGRES_USER",
                              f"{db_prefix}_PASSWORD": "POSTGRES_PASSWORD"}
                    settings = [entry for entry in settings if entry["name"] not in db_env]
                    settings += [secret_env(key, "postgres-secret", source) for key, source in db_env.items()]
                    settings += [env("SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE", "6"),
                                 env("SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE", "1")]
                    settings.append(env("JAVA_TOOL_OPTIONS", "-Xmx460m -XX:MaxRAMPercentage=60.0"))
                    container["env"] = settings
                if name == "postgres":
                    persist(pod, "postgres-data", "postgres-data")
                if name.startswith("redis-"):
                    obj["spec"]["strategy"] = {"type": "Recreate"}
                    persist(pod, f"{name}-data", f"{name}-data")
                    if "--appendonly" not in container["args"]:
                        container["args"] += ["--appendonly", "yes"]
                    container["resources"]["limits"]["memory"] = (
                        "320Mi" if name == "redis-state" else "448Mi")
                if name == "keycloak":
                    obj["spec"]["strategy"] = {"type": "Recreate"}
                    container["image"] = "quay.io/keycloak/keycloak:26.8.2"
                    container["args"][0] = "start"
                    container["env"] = [entry for entry in container["env"]
                                        if entry["name"] not in (
                                            "KEYCLOAK_ADMIN", "KEYCLOAK_ADMIN_PASSWORD", "KC_HOSTNAME_STRICT")]
                    container["env"] += [
                        secret_env("KC_BOOTSTRAP_ADMIN_USERNAME", "keycloak-secret", "username"),
                        secret_env("KC_BOOTSTRAP_ADMIN_PASSWORD", "keycloak-secret", "password"),
                        env("KC_HOSTNAME", f"https://{AUTH}"), env("KC_PROXY_HEADERS", "xforwarded"),
                        env("KC_HTTP_ENABLED", "true"),
                        env("KC_CACHE", "local"),
                        env("JAVA_TOOL_OPTIONS", "-Xmx600m -XX:MaxRAMPercentage=60.0"),
                    ]
                    container["volumeMounts"] = [dict(
                        name="realm-import", mountPath="/opt/keycloak/data/import", readOnly=True),
                        dict(name="keycloak-data", mountPath="/opt/keycloak/data/transaction-logs")]
                    pod["volumes"] = [{"name": "realm-import", "secret": {"secretName": "keycloak-realm"}}]
                    persist(pod, "keycloak-data", "keycloak-data")
            if kind == "GRPCRoute":
                obj["spec"]["hostnames"] = [API]
                for parent in obj["spec"]["parentRefs"]:
                    parent["sectionName"] = "api-https"
            if kind == "BackendTLSPolicy":
                obj["apiVersion"] = "gateway.networking.k8s.io/v1"
            if kind == "Service" and name in APPS:
                for port in obj["spec"]["ports"]:
                    if port["name"] == "grpc":
                        port["appProtocol"] = "kubernetes.io/h2c"
            if kind == "SecurityPolicy":
                provider = obj["spec"]["jwt"]["providers"][0]
                provider.update(name="keycloak", issuer=f"https://{AUTH}/realms/FitAssistant")
                obj["spec"]["jwt"]["providers"] = [provider]
            yield obj


def workload(name, image, port, settings, request, limit, data_path=None):
    labels = {"app": name}
    yield resource("Service", name, spec={"selector": labels, "ports": [{"port": port}]})
    container = {
        "name": name, "image": image, "env": [env(key, value) for key, value in settings.items()],
        "resources": {"requests": {"memory": request}, "limits": {"memory": limit}},
        "readinessProbe": {"tcpSocket": {"port": port}, "periodSeconds": 5},
    }
    pod = {"enableServiceLinks": False, "containers": [container]}
    if data_path:
        pod["securityContext"] = {"fsGroup": 1000}
        container["volumeMounts"] = [{"name": "kafka-data", "mountPath": data_path}]
        persist(pod, "kafka-data", "kafka-data")
    yield resource("Deployment", name, version="apps/v1", spec={
        "replicas": 1, "strategy": {"type": "Recreate"}, "selector": {"matchLabels": labels},
        "template": {"metadata": {"labels": labels}, "spec": pod},
    })


def infrastructure():
    for name, size in (("postgres-data", "12Gi"), ("redis-state-data", "2Gi"),
                       ("redis-cache-data", "2Gi"), ("kafka-data", "12Gi"), ("keycloak-data", "1Gi")):
        yield claim(name, size)
    compose = yaml.safe_load((BASE.parent / "docker-compose.local.yml").read_text(encoding="utf-8"))
    kafka = compose["services"]["kafka"]
    settings = {key: str(value) for key, value in kafka["environment"].items()}
    settings.update(
        KAFKA_LISTENERS="INTERNAL://:9092,CONTROLLER://:9093",
        KAFKA_ADVERTISED_LISTENERS="INTERNAL://kafka:9092",
        KAFKA_LISTENER_SECURITY_PROTOCOL_MAP="INTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT",
        KAFKA_CONTROLLER_QUORUM_VOTERS="1@localhost:9093",
        KAFKA_HEAP_OPTS="-Xms192m -Xmx384m", JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=55.0",
        KAFKA_LOG_RETENTION_HOURS="24", KAFKA_LOG_RETENTION_BYTES="536870912",
        KAFKA_LOG_SEGMENT_BYTES="67108864", KAFKA_LOG_ROLL_MS="3600000",
    )
    yield from workload("kafka", kafka["image"], 9092, settings, "448Mi", "960Mi",
                        "/var/lib/kafka/data")
    registry = compose["services"]["schema-registry"]
    settings = {key: str(value) for key, value in registry["environment"].items()}
    settings.update(SCHEMA_REGISTRY_KAFKASTORE_BOOTSTRAP_SERVERS="kafka:9092",
                    SCHEMA_REGISTRY_HEAP_OPTS="-Xms96m -Xmx300m",
                    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60.0")
    yield from workload("schema-registry", registry["image"], 8081, settings, "256Mi", "560Mi")
    yield from website()


def website():
    """Информационный сайт: политика, удаление аккаунта и страницы ссылок на карточки."""
    here = Path(__file__).parent
    pages = {name: (here / name).read_text(encoding="utf-8") for name in ("index.html", "card.html")}
    # Отпечаток ключа подписи известен только после его создания, поэтому файла может не быть.
    if (here / "assetlinks.json").exists():
        pages["assetlinks.json"] = (here / "assetlinks.json").read_text(encoding="utf-8")
    settings = (here / "site.conf").read_text(encoding="utf-8")
    yield resource("ConfigMap", "privacy-page", data=pages)
    yield resource("ConfigMap", "privacy-page-nginx", data={"default.conf": settings})
    site = list(workload("privacy-page", "nginx:alpine", 80, {}, "16Mi", "48Mi"))
    template = site[1]["spec"]["template"]
    # Nginx читает настройки только при запуске: их изменение перезапускает под.
    template["metadata"]["annotations"] = {
        "fitassistant/site-conf": hashlib.sha256(settings.encode()).hexdigest()[:16]}
    pod = template["spec"]
    pod["volumes"] = [{"name": "page", "configMap": {"name": "privacy-page"}},
                      {"name": "settings", "configMap": {"name": "privacy-page-nginx"}}]
    pod["containers"][0]["volumeMounts"] = [
        {"name": "page", "mountPath": "/usr/share/nginx/html", "readOnly": True},
        {"name": "settings", "mountPath": "/etc/nginx/conf.d", "readOnly": True}]
    yield from site


def gateway(tls):
    version = "gateway.networking.k8s.io/v1"
    edge_paths = ("01-gateway-class.yaml", "05-security-policy.yaml",
                  "06-backend-traffic-policy.yaml", "07-client-traffic-policy.yaml")
    for path in edge_paths:
        for obj in yaml.safe_load_all((BASE / "gateway" / path).read_text(encoding="utf-8")):
            if tls and obj["kind"] == "ClientTrafficPolicy":
                obj["spec"]["tls"] = {"alpnProtocols": ["h2", "http/1.1"]}
            if obj["kind"] == "EnvoyProxy":
                kube = obj["spec"]["provider"]["kubernetes"]
                kube["envoyService"] = {"type": "ClusterIP"}
                ports = kube["envoyDeployment"]["patch"]["value"]["spec"]["template"]["spec"]["containers"][0]["ports"]
                ports[:] = [entry for entry in ports if entry["hostPort"] != 9090]
                patch = yaml.safe_load((BASE / "recipe" / "envoy-client-tls.patch.yaml").read_text())
                obj["spec"]["backendTLS"] = patch["spec"]["backendTLS"]
            if obj["kind"] == "SecurityPolicy":
                provider = obj["spec"]["jwt"]["providers"][0]
                provider.update(name="keycloak", issuer=f"https://{AUTH}/realms/FitAssistant")
                obj["spec"]["jwt"]["providers"] = [provider]
            yield obj
    allowed = {"namespaces": {"from": "All"}}
    listeners = [{"name": "http", "protocol": "HTTP", "port": 80, "allowedRoutes": allowed}]
    if tls:
        for prefix, host in (("api", API), ("auth", AUTH), ("site", DOMAIN)):
            listeners.append({
                "name": f"{prefix}-https", "hostname": host, "protocol": "HTTPS", "port": 443,
                "tls": {"mode": "Terminate", "certificateRefs": [{"name": "public-tls"}]},
                "allowedRoutes": allowed,
            })
    yield resource("Gateway", "main-gateway", EDGE_NS, version, spec={
        "gatewayClassName": "envoy-gateway", "listeners": listeners,
    })
    parent = {"name": "main-gateway", "namespace": EDGE_NS}
    if tls:
        for host, section, name, port, prefixes in (
            (AUTH, "auth-https", "keycloak", 8080, ("/realms/FitAssistant", "/resources")),
            (DOMAIN, "site-https", "privacy-page", 80, ("/",)),
        ):
            yield resource("HTTPRoute", name, version=version, spec={
                "parentRefs": [dict(parent, sectionName=section)], "hostnames": [host],
                "rules": [{"matches": [{"path": {"type": "PathPrefix", "value": prefix}}
                                       for prefix in prefixes],
                           "backendRefs": [{"name": name, "port": port}]}],
            })
        yield resource("HTTPRoute", "https-redirect", version=version, spec={
            "parentRefs": [dict(parent, sectionName="http")], "hostnames": [DOMAIN, AUTH, API],
            "rules": [{"filters": [{"type": "RequestRedirect",
                                   "requestRedirect": {"scheme": "https", "statusCode": 301}}]}],
        })
    else:
        yield resource("HTTPRoute", "privacy-http", version=version, spec={
            "parentRefs": [dict(parent, sectionName="http")], "hostnames": [DOMAIN],
            "rules": [{"backendRefs": [{"name": "privacy-page", "port": 80}]}],
        })


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("phase", choices=("infrastructure", "apps", "gateway", "https"))
    parser.add_argument("--tag", default="production")
    args = parser.parse_args()
    if args.phase == "infrastructure":
        items = [*infrastructure(), *kubernetes_base(args.tag, True),
                 yaml.safe_load((Path(__file__).parent / "postgres-backup.yaml").read_text())]
    elif args.phase == "apps":
        items = list(kubernetes_base(args.tag, False))
    else:
        items = list(gateway(args.phase == "https"))
    print(json.dumps({"apiVersion": "v1", "kind": "List", "items": items}))


if __name__ == "__main__":
    main()
