#!/bin/sh
# Backs up every hosted business (change cloud-hosting, design D9). Runs in the backup container:
#   backup.sh            all businesses now
#   backup.sh <code>     one business now
#   backup.sh --daily    all businesses every day at $POS_BACKUP_TIME (local time), forever
# Per business: /backups/<code>/paynash-<code>-<stamp>.dump (pg_dump custom format) and
# paynash-<code>-<stamp>-images.tar.gz, copied to $POS_BACKUP_REMOTE/<code>/ when set. Files older than
# $POS_BACKUP_KEEP_DAYS days are deleted locally and remotely. A failing business is reported and the others go on.
set -eu

keep=${POS_BACKUP_KEEP_DAYS:-14}

role_of() {
	echo "pos_$(echo "$1" | tr '-' '_')"
}

codes() {
	for f in /tenants/*.env; do
		[ -f "$f" ] && sed -n 's/^POS_TENANT_CODE=//p' "$f"
	done
	return 0
}

backup_one() {
	code=$1
	stamp=$2
	dir="/backups/$code"
	name="paynash-$code-$stamp"
	mkdir -p "$dir"
	# Temporary names first, so a half-written file never looks like a backup.
	pg_dump --format=custom --dbname="$(role_of "$code")" --file="$dir/.$name.dump.tmp"
	if [ -d "/images/$code" ]; then
		tar -czf "$dir/.$name-images.tar.gz.tmp" -C "/images/$code" .
	else
		tar -czf "$dir/.$name-images.tar.gz.tmp" -T /dev/null
	fi
	mv "$dir/.$name.dump.tmp" "$dir/$name.dump"
	mv "$dir/.$name-images.tar.gz.tmp" "$dir/$name-images.tar.gz"
	find "$dir" -maxdepth 1 -name 'paynash-*' -mtime "+$keep" -delete
	if [ -n "${POS_BACKUP_REMOTE:-}" ]; then
		rclone copy "$dir" "$POS_BACKUP_REMOTE/$code" --include "$name*"
		rclone delete "$POS_BACKUP_REMOTE/$code" --min-age "${keep}d"
	fi
	echo "$(date -Iseconds) backup $name written${POS_BACKUP_REMOTE:+ and copied to $POS_BACKUP_REMOTE/$code}"
}

backup_all() {
	stamp=$(date +%Y-%m-%d_%H%M)
	failed=""
	for code in ${1:-$(codes)}; do
		backup_one "$code" "$stamp" || {
			echo "$(date -Iseconds) BACKUP FAILED $code" >&2
			failed="$failed $code"
		}
	done
	[ -z "$failed" ] || return 1
}

if [ "${1:-}" != "--daily" ]; then
	backup_all "${1:-}"
	exit $?
fi

[ -n "${POS_BACKUP_REMOTE:-}" ] || echo "WARNING: POS_BACKUP_REMOTE is empty, backups stay on this server only" >&2
while true; do
	now=$(date +%s)
	next=$(date -d "$POS_BACKUP_TIME" +%s)
	[ "$next" -gt "$now" ] || next=$((next + 86400))
	echo "$(date -Iseconds) next backup at $(date -d "@$next" '+%Y-%m-%d %H:%M')"
	sleep $((next - now))
	backup_all || true
done
