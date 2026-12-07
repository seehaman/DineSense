#!/bin/sh
# Every automated test: Python brain unit tests, Java table rules, end-to-end (no cameras needed).
cd "$(dirname "$0")/.." || exit 1
status=0
echo "== Python unit tests"
.venv/bin/python -m unittest discover -s tests/python -t . || status=1
tests/run_java_tests.sh || status=1
echo; [ $status -eq 0 ] && echo "ALL TESTS PASSED" || echo "SOME TESTS FAILED"
exit $status
