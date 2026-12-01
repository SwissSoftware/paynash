#!/bin/sh
# Self-test of the hosted setup (change cloud-hosting, task 4.6). For CI and local trials only: it needs
# POS_CLOUD_DOMAIN ending in ".test" and POS_CADDY_GLOBAL=local_certs in .env, and creates the businesses
# "baeren" and "sonne" unless they exist. Remove the trial with:
#   docker compose --env-file .env -f compose.yml -f compose.tenants.yml down -v
#   rm -rf tenants/*.env caddy/*.caddy compose.tenants.yml backups .caddy-root.crt .create-*.log
set -eu

cd "$(dirname "$0")"

envval() {
	sed -n "s/^$1=//p" "$2" | tail -n 1
}

domain=$(envval POS_CLOUD_DOMAIN .env)
case "$domain" in
*.test) ;;
*) echo "selftest.sh: only for a trial setup (POS_CLOUD_DOMAIN must end in .test)" >&2; exit 1 ;;
esac
case "$(envval POS_CADDY_GLOBAL .env)" in
*local_certs*) ;;
*) echo "selftest.sh: POS_CADDY_GLOBAL must be local_certs" >&2; exit 1 ;;
esac

dc() {
	docker compose --env-file .env -f compose.yml -f compose.tenants.yml "$@"
}

fail() {
	echo "SELFTEST FAILED: $*" >&2
	exit 1
}

ok() {
	echo "ok - $*"
}

# HTTPS to this machine with Caddy's own root certificate.
req() {
	curl -sS --max-time 10 --cacert .caddy-root.crt --connect-to "::127.0.0.1:" "$@"
}

status() {
	req -o /dev/null -w '%{http_code}' "$@"
}

login() {
	status -X POST -H 'Content-Type: application/json' \
		-d "{\"username\":\"admin\",\"pin\":\"$2\"}" "https://$1.$domain/api/auth/login"
}

# --- create

for code in baeren sonne; do
	[ -f "tenants/$code.env" ] && continue
	name=$([ $code = baeren ] && echo "Restaurant Bären" || echo "Gasthof Sonne")
	./tenant.sh create "$code" "$name" | tee ".create-$code.log"
done
baeren_pin=$(sed -n 's/.*one-time PIN \([0-9][0-9]*\).*/\1/p' .create-baeren.log | tail -n 1)
sonne_pin=$(sed -n 's/.*one-time PIN \([0-9][0-9]*\).*/\1/p' .create-sonne.log | tail -n 1)
[ -n "$baeren_pin" ] && [ -n "$sonne_pin" ] || fail "no one-time PIN printed"
ok "two businesses created"

# --- reachability and certificates

for code in baeren sonne; do
	req "https://$code.$domain/api/health" | grep -q '"UP"' || fail "$code health over HTTPS"
	[ "$(status "https://$code.$domain/")" = 200 ] || fail "$code web app"
done
ok "both answer over HTTPS with a certificate from the server's CA"

[ "$(curl -sS -o /dev/null -w '%{http_code}' --connect-to '::127.0.0.1:' "http://baeren.$domain/")" = 308 ] ||
	fail "HTTP is not redirected to HTTPS"
ok "HTTP redirects to HTTPS"

if req -o /dev/null "https://nobody.$domain/" 2>/dev/null; then
	fail "an unknown subdomain answered"
fi
ok "unknown subdomain gets no answer"

req "https://baeren.$domain/api/installation" | grep -q '"businessName":"Restaurant Bären"' || fail "business name of baeren"
req "https://sonne.$domain/api/installation" | grep -q '"businessName":"Gasthof Sonne"' || fail "business name of sonne"
ok "business name without login"

[ "$(status "https://baeren.$domain/api/v3/api-docs")" != 200 ] || fail "API description is public"
ok "API description not public"

# --- separation

[ "$(login baeren "$baeren_pin")" = 200 ] || fail "admin login at baeren"
[ "$(login sonne "$baeren_pin")" = 401 ] || fail "baeren's admin PIN works at sonne"
ok "login does not cross businesses"

pw=$(envval POS_DB_PASSWORD tenants/baeren.env)
if dc exec -T -e PGPASSWORD="$pw" postgres psql -h 127.0.0.1 -U pos_baeren -d pos_sonne -c 'SELECT 1' >/dev/null 2>&1; then
	fail "role pos_baeren can connect to pos_sonne"
fi
dc exec -T -e PGPASSWORD="$pw" postgres psql -h 127.0.0.1 -U pos_baeren -d pos_baeren -c 'SELECT 1' >/dev/null ||
	fail "role pos_baeren cannot connect to its own database"
ok "each database role reaches only its own database"

./tenant.sh create baeren "Again" >/dev/null 2>&1 && fail "duplicate code accepted"
./tenant.sh create "Bären 1" "Invalid" >/dev/null 2>&1 && fail "invalid code accepted"
ok "duplicate and invalid codes rejected"

# --- suspend and resume

./tenant.sh suspend sonne >/dev/null
[ "$(status "https://sonne.$domain/api/installation")" = 503 ] || fail "suspended business does not answer 503"
[ "$(status "https://sonne.$domain/")" = 503 ] || fail "suspended business does not show the page"
[ "$(status "https://baeren.$domain/api/installation")" = 200 ] || fail "baeren affected by suspending sonne"
./tenant.sh resume sonne >/dev/null
req "https://sonne.$domain/api/installation" | grep -q 'Gasthof Sonne' || fail "sonne data lost after resume"
ok "suspend and resume keep the data"

# --- backup and restore of one business

./tenant.sh backup >/dev/null
stamp=$(ls backups/baeren | sed -n 's/^paynash-baeren-\(.*\)\.dump$/\1/p' | tail -n 1)
[ -n "$stamp" ] || fail "no backup of baeren"
[ -n "$(ls backups/sonne/*.dump 2>/dev/null)" ] || fail "no backup of sonne"
ok "backup written for every business"

printf "UPDATE installation_settings SET business_name = 'Changed' WHERE id = 1;\n" |
	dc exec -T postgres psql -q -U postgres -d pos_baeren
./tenant.sh restore baeren "$stamp" >/dev/null
req "https://baeren.$domain/api/installation" | grep -q 'Restaurant Bären' || fail "baeren not restored"
req "https://sonne.$domain/api/installation" | grep -q 'Gasthof Sonne' || fail "sonne changed by restoring baeren"
[ "$(login baeren "$baeren_pin")" = 200 ] || fail "admin login at baeren after restore"
ok "one business restored, the other unchanged"

echo "selftest passed"
