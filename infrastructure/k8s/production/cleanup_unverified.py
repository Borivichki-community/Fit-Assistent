#!/usr/bin/env python3
"""Removes accounts that did not confirm their e-mail in time, so the name and the address become free again.

An account is removed only if all of this holds: the address is not confirmed and Keycloak still asks to
confirm it, the account is older than the term, it has no linked login (Yandex ID and others), no open
session and no rows in the application databases. Any error stops the run without removing that account.
Run with --dry-run to only list. Started every minute by fitassistant-unverified.timer.
"""
import argparse
import base64
import json
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request

NAMESPACE = "budget-nutritionist"
REALM = "FitAssistant"
# The time given to confirm the address: a link lives 10 minutes and can be sent once more after them
# (emailResendCooldownSeconds of the VERIFY_EMAIL action).
TERM_SECONDS = 1200
# A fault in the data must not empty the realm in one run.
MAX_PER_RUN = 20
DATABASES = ("profile_db", "diary_db", "catalog_db", "recipe_db")
# The columns that name the owner of a row; the same list as in admin.sh delete-user.
OWNER_COLUMNS = ("user_id", "author_id", "owner_id", "coach_id", "student_id", "client_id", "follower_id",
                 "target_user_id", "actor_id")
USER_ID = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")


def is_expired(user, now_ms, term_seconds):
    created = user.get("createdTimestamp")
    return bool(
        USER_ID.fullmatch(user.get("id", ""))
        and user.get("emailVerified") is False
        and "VERIFY_EMAIL" in user.get("requiredActions", [])
        and not user.get("serviceAccountClientId")
        and isinstance(created, int)
        and now_ms - created >= term_seconds * 1000
    )


def cleanup(keycloak, has_data, now_ms, term_seconds=TERM_SECONDS, limit=MAX_PER_RUN, dry_run=False, log=print):
    """Returns the ids that were removed (with dry_run - that would be removed)."""
    removed = []
    for user in keycloak.unverified():
        if not is_expired(user, now_ms, term_seconds):
            continue
        user_id = user["id"]
        if keycloak.linked_logins(user_id) or keycloak.sessions(user_id) or has_data(user_id):
            continue
        if len(removed) >= limit:
            log("limit of %d per run reached, the rest wait for the next run" % limit)
            break
        # Only the id goes to the journal: the name and the address are personal data.
        log("%s unconfirmed account %s" % ("would remove" if dry_run else "removing", user_id))
        if not dry_run:
            keycloak.delete(user_id)
        removed.append(user_id)
    return removed


def kubectl(*arguments):
    return subprocess.run(["k3s", "kubectl", "-n", NAMESPACE, *arguments], check=True, capture_output=True,
                          text=True, timeout=60).stdout


class Keycloak:
    def __init__(self):
        service = json.loads(kubectl("get", "service", "keycloak", "-o", "json"))
        secret = json.loads(kubectl("get", "secret", "keycloak-secret", "-o", "json"))["data"]
        self.base = "http://%s:%d" % (service["spec"]["clusterIP"], service["spec"]["ports"][0]["port"])
        form = {"grant_type": "password", "client_id": "admin-cli",
                "username": base64.b64decode(secret["username"]).decode(),
                "password": base64.b64decode(secret["password"]).decode()}
        answer = self._send(urllib.request.Request(self.base + "/realms/master/protocol/openid-connect/token",
                                                   data=urllib.parse.urlencode(form).encode()))
        self.token = answer["access_token"]

    @staticmethod
    def _send(request):
        with urllib.request.urlopen(request, timeout=20) as response:
            body = response.read()
        return json.loads(body) if body else None

    def _call(self, path, method="GET"):
        request = urllib.request.Request("%s/admin/realms/%s/%s" % (self.base, REALM, path), method=method,
                                         headers={"Authorization": "Bearer " + self.token})
        return self._send(request)

    def unverified(self):
        return self._call("users?emailVerified=false&briefRepresentation=false&max=200")

    def linked_logins(self, user_id):
        return self._call("users/%s/federated-identity" % user_id)

    def sessions(self, user_id):
        return self._call("users/%s/sessions" % user_id)

    def delete(self, user_id):
        self._call("users/%s" % user_id, method="DELETE")


def owned_rows_query(user_id):
    if not USER_ID.fullmatch(user_id):
        raise ValueError("unexpected user id")
    columns = ", ".join("'%s'" % name for name in OWNER_COLUMNS)
    return (
        "select coalesce(sum((xpath('/row/c/text()', query_to_xml(format("
        "'select count(*) as c from %%I.%%I where %%I::text = %%L', c.table_schema, c.table_name, c.column_name, "
        "'%s'), false, true, '')))[1]::text::bigint), 0) "
        "from information_schema.columns c join information_schema.tables t using (table_schema, table_name) "
        "where t.table_type = 'BASE TABLE' and c.table_schema not in ('pg_catalog', 'information_schema') "
        "and c.column_name in (%s)" % (user_id, columns)
    )


def has_application_data(user_id):
    query = owned_rows_query(user_id)
    for database in DATABASES:
        count = kubectl("exec", "postgres-0", "--", "psql", "-X", "-U", "postgres", "-d", database, "-At",
                        "-v", "ON_ERROR_STOP=1", "-c", query)
        if int(count.strip()) > 0:
            return True
    return False


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--dry-run", action="store_true", help="only list what would be removed")
    arguments = parser.parse_args()
    removed = cleanup(Keycloak(), has_application_data, int(time.time() * 1000), dry_run=arguments.dry_run)
    if arguments.dry_run:
        print("total: %d" % len(removed))


if __name__ == "__main__":
    sys.exit(main())
