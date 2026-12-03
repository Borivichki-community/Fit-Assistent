"""Печатает упавшие тесты из отчётов JUnit аннотациями GitHub Actions."""
import glob
import xml.etree.ElementTree as ElementTree

LIMIT = 20


def escape(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


found = 0
for report in glob.glob("**/build/test-results/**/*.xml", recursive=True):
    for case in ElementTree.parse(report).getroot().iter("testcase"):
        failure = case.find("failure")
        if failure is None:
            failure = case.find("error")
        if failure is None or found >= LIMIT:
            continue
        found += 1
        name = f"{case.get('classname')}.{case.get('name')}"
        print(f"::error title={escape(name)}::{escape((failure.get('message') or '')[:500])}")
print(f"failed tests: {found}")
