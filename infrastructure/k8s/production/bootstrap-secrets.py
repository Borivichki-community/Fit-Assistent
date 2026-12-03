"""Create production credentials on the k3s server without printing their values."""

import json
import secrets
import subprocess
import tempfile
from pathlib import Path

from render import APP_NS, BASE, EDGE_NS, resource


def kubectl(*args, data=None):
    return subprocess.check_output(["k3s", "kubectl", *args], input=data, text=True).strip()


def exists(kind, name, namespace):
    return bool(kubectl("-n", namespace, "get", kind, name, "--ignore-not-found", "-o", "name"))


def create_secret(name, fields, namespace=APP_NS, secret_type="Opaque"):
    if not exists("secret", name, namespace):
        obj = resource("Secret", name, namespace, type=secret_type, stringData=fields)
        print(kubectl("create", "-f", "-", data=json.dumps(obj)))


def openssl(*args):
    subprocess.run(["openssl", *map(str, args)], stdout=subprocess.DEVNULL,
                   stderr=subprocess.DEVNULL, check=True)


def internal_tls():
    identities = (
        ("recipe-server-tls", APP_NS, f"recipe-ai-service.{APP_NS}.svc.cluster.local", "serverAuth"),
        ("recipe-envoy-client-tls", EDGE_NS, "fitassistant-envoy", "clientAuth"),
        ("recipe-diary-client-tls", APP_NS, "fitassistant-diary", "clientAuth"),
    )
    with tempfile.TemporaryDirectory(dir="/run") as tmp:
        work = Path(tmp)
        ca_cert = work / "ca.crt"
        ca_key = work / "ca.key"
        if exists("secret", "recipe-ca", APP_NS):
            for path in (ca_cert, ca_key):
                path.write_text(kubectl("-n", APP_NS, "get", "secret", "recipe-ca", "-o",
                                        f'go-template={{{{index .data "{path.name}" | base64decode}}}}'))
        else:
            openssl("req", "-x509", "-newkey", "rsa:3072", "-nodes", "-days", "1825",
                    "-subj", "/CN=FitAssistant production CA", "-keyout", ca_key, "-out", ca_cert)
            create_secret("recipe-ca", {path.name: path.read_text() for path in (ca_cert, ca_key)})
        if not exists("configmap", "recipe-server-ca", APP_NS):
            print(kubectl("-n", APP_NS, "create", "configmap", "recipe-server-ca",
                          f"--from-file=ca.crt={ca_cert}"))
        for name, namespace, host, usage in identities:
            if exists("secret", name, namespace):
                continue
            cert, key, csr, ext = (work / item for item in ("tls.crt", "tls.key", "tls.csr", "ext"))
            ext.write_text(f"subjectAltName=DNS:{host}\nextendedKeyUsage={usage}\n")
            openssl("req", "-new", "-newkey", "rsa:2048", "-nodes", "-subj",
                    f"/CN={host}", "-keyout", key, "-out", csr)
            openssl("x509", "-req", "-in", csr, "-CA", ca_cert, "-CAkey", ca_key, "-CAcreateserial",
                    "-days", "365", "-extfile", ext, "-out", cert)
            fields = {path.name: path.read_text() for path in (cert, key)}
            if usage == "serverAuth":
                fields["client-ca.crt"] = ca_cert.read_text()
            create_secret(name, fields, namespace, "kubernetes.io/tls")


def main():
    create_secret("postgres-secret", {
        "POSTGRES_USER": "postgres", "POSTGRES_DB": "profile_db",
        "POSTGRES_PASSWORD": secrets.token_urlsafe(36),
    })
    create_secret("keycloak-secret", {"username": "admin", "password": secrets.token_urlsafe(36)})
    realm = json.loads((BASE.parent / "keycloak" / "fitassistant-realm.json").read_text())
    realm.pop("users", None)
    realm.pop("identityProviders", None)
    realm.update(sslRequired="external", bruteForceProtected=True, resetPasswordAllowed=False)
    for client in realm["clients"]:
        client["directAccessGrantsEnabled"] = False
        client["webOrigins"] = []
        client["redirectUris"] = [uri for uri in client.get("redirectUris", [])
                                  if uri.startswith("com.budgetntr.fitassistant://")]
        if not client["publicClient"]:
            client["secret"] = secrets.token_urlsafe(36)
            client["standardFlowEnabled"] = False
    create_secret("keycloak-realm", {"FitAssistant-realm.json": json.dumps(realm)})
    internal_tls()


if __name__ == "__main__":
    main()
