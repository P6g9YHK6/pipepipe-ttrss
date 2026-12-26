#!/usr/bin/env bash
# Starts a throwaway Tiny Tiny RSS on http://127.0.0.1:8480 with known feeds, for the tests.
# Made for GitHub's Ubuntu runners: it takes over their PostgreSQL, so don't run it elsewhere.
#
#     scripts/test-server.sh <folder for the server> [<feeds.sql>]
#
# TTRSS_COMMIT picks another version, "main" for the newest.
#
# User admin, password test-pass. The feeds go straight into the database, and
# test-plugin stands in for a channel to subscribe to.
set -euo pipefail

[ -n "${CI:-}" ] || { echo "Only meant for CI, see the comment at the top" >&2; exit 1; }
commit=${TTRSS_COMMIT:-eb020ee52d32238344959f468b6c91b7d3f46fea} # 2026-12-23
here=$(cd "$(dirname "$0")" && pwd)
dir=$1
feeds=$(realpath "${2:-$here/test-feeds.sql}")

mkdir -p "$dir"
git -C "$dir" init -q
git -C "$dir" fetch -q --depth 1 https://github.com/tt-rss/tt-rss.git "$commit"
git -C "$dir" checkout -q FETCH_HEAD

sudo systemctl start postgresql
sudo -u postgres psql -q -c "create role ttrss login password 'ttrss'" -c "create database ttrss owner ttrss encoding 'UTF8' template template0"

export TTRSS_DB_HOST=127.0.0.1 TTRSS_DB_PORT=5432 TTRSS_DB_USER=ttrss TTRSS_DB_NAME=ttrss TTRSS_DB_PASS=ttrss
export TTRSS_SELF_URL_PATH=http://127.0.0.1:8480
export TTRSS_PLUGINS="auth_internal, test_feed"
mkdir -p "$dir/plugins.local/test_feed"
cp "$here/test-plugin/init.php" "$dir/plugins.local/test_feed/"
cd "$dir"
php update.php --update-schema=force-yes
php update.php --user-set-password admin:test-pass
php update.php --user-enable-api admin:1
PGPASSWORD=ttrss psql -q -v ON_ERROR_STOP=1 -h 127.0.0.1 -U ttrss ttrss -f "$feeds"

PHP_CLI_SERVER_WORKERS=6 nohup php -S 127.0.0.1:8480 -t . > server.log 2>&1 &
curl -sS --retry 20 --retry-delay 1 --retry-connrefused --max-time 20 -H 'Content-Type: application/json' \
  -d '{"op":"login","user":"admin","password":"test-pass"}' http://127.0.0.1:8480/api/ | grep -q session_id
echo "Tiny Tiny RSS is ready"
