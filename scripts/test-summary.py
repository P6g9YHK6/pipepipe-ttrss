#!/usr/bin/env python3
"""Turns the unit test results into Markdown for a CI job summary.

    scripts/test-summary.py build/test-results/test >> "$GITHUB_STEP_SUMMARY"

Reports missing results instead of failing, so it can run after a broken build too.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET

suites = [ET.parse(path).getroot() for path in sorted(glob.glob(os.path.join(sys.argv[1], 'TEST-*.xml')))]
print('### Unit tests\n')
if not suites:
    print('No results, the tests did not run.')
    sys.exit()

print('| | Class | Tests | Failed | Skipped |')
print('| --- | --- | ---: | ---: | ---: |')
failures = []
for suite in suites:
    name = suite.get('name', '').rsplit('.', 1)[-1]
    failed = int(suite.get('failures', 0)) + int(suite.get('errors', 0))
    print(f'| {"❌" if failed else "✅"} | {name} | {suite.get("tests")} | {failed} | {suite.get("skipped")} |')
    for case in suite.iter('testcase'):
        for problem in case.findall('failure') + case.findall('error'):
            message = (problem.get('message') or 'failed').splitlines()[0]
            failures.append(f'- `{name}.{case.get("name")}`: {message}')
if failures:
    print('\n**Failures**\n')
    print('\n'.join(failures))
