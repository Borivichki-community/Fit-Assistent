"""python -m unittest discover -s infrastructure/k8s/production -p "test_*.py" """
import unittest

import cleanup_unverified as subject

NOW = 1_800_000_000_000
OLD = NOW - 1_201_000


def user(number, **changes):
    base = {"id": "00000000-0000-0000-0000-%012d" % number, "emailVerified": False,
            "requiredActions": ["VERIFY_EMAIL"], "createdTimestamp": OLD}
    base.update(changes)
    return base


class FakeKeycloak:
    def __init__(self, users, linked=(), signed_in=()):
        self.users, self.linked, self.signed_in, self.deleted = users, set(linked), set(signed_in), []

    def unverified(self):
        return self.users

    def linked_logins(self, user_id):
        return [{"identityProvider": "yandex"}] if user_id in self.linked else []

    def sessions(self, user_id):
        return [{"id": "s"}] if user_id in self.signed_in else []

    def delete(self, user_id):
        self.deleted.append(user_id)


def run(keycloak, with_data=(), **options):
    return subject.cleanup(keycloak, lambda user_id: user_id in with_data, NOW, log=lambda line: None, **options)


class CleanupTest(unittest.TestCase):
    def test_removes_an_unconfirmed_account_after_the_term(self):
        keycloak = FakeKeycloak([user(1)])
        self.assertEqual([user(1)["id"]], run(keycloak))
        self.assertEqual([user(1)["id"]], keycloak.deleted)

    def test_keeps_a_fresh_confirmed_or_unasked_account(self):
        keycloak = FakeKeycloak([
            user(1, createdTimestamp=NOW - 1_199_000),
            user(2, emailVerified=True),
            user(3, requiredActions=[]),
            user(4, serviceAccountClientId="service"),
            user(5, createdTimestamp=None),
        ])
        self.assertEqual([], run(keycloak))
        self.assertEqual([], keycloak.deleted)

    def test_keeps_an_account_that_has_been_used(self):
        keycloak = FakeKeycloak([user(1), user(2), user(3)], linked=[user(1)["id"]], signed_in=[user(2)["id"]])
        self.assertEqual([], run(keycloak, with_data=[user(3)["id"]]))
        self.assertEqual([], keycloak.deleted)

    def test_a_failed_data_check_removes_nothing(self):
        keycloak = FakeKeycloak([user(1)])

        def broken(user_id):
            raise OSError("database is not reachable")

        with self.assertRaises(OSError):
            subject.cleanup(keycloak, broken, NOW, log=lambda line: None)
        self.assertEqual([], keycloak.deleted)

    def test_dry_run_and_limit(self):
        keycloak = FakeKeycloak([user(1), user(2), user(3)])
        self.assertEqual(3, len(run(keycloak, dry_run=True)))
        self.assertEqual([], keycloak.deleted)
        self.assertEqual(2, len(run(keycloak, limit=2)))
        self.assertEqual(2, len(keycloak.deleted))

    def test_the_data_query_refuses_anything_but_an_id(self):
        self.assertIn("target_user_id", subject.owned_rows_query(user(1)["id"]))
        with self.assertRaises(ValueError):
            subject.owned_rows_query("x' or '1'='1")


if __name__ == "__main__":
    unittest.main()
