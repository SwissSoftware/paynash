#!/bin/sh
# Restores one hosted business from a backup written by backup.sh (change cloud-hosting, design D9).
# Called by tenant.sh restore, which stops the business's backend first:
#   restore.sh <code> <stamp> --check   only make sure the backup is here (fetching it from the remote if needed)
#   restore.sh <code> <stamp>           replace that business's database and images with the backup
# Stops at the first error; the database restore runs in one transaction and leaves the database unchanged then.
set -eu

code=${1:?usage: restore.sh <code> <stamp> [--check]}
stamp=${2:?usage: restore.sh <code> <stamp> [--check]}
role="pos_$(echo "$code" | tr '-' '_')"
dir="/backups/$code"
dump="$dir/paynash-$code-$stamp.dump"
images="$dir/paynash-$code-$stamp-images.tar.gz"

if { [ ! -f "$dump" ] || [ ! -f "$images" ]; } && [ -n "${POS_BACKUP_REMOTE:-}" ]; then
	mkdir -p "$dir"
	rclone copy "$POS_BACKUP_REMOTE/$code" "$dir" --include "paynash-$code-$stamp*"
fi
[ -f "$dump" ] || { echo "missing $dump" >&2; exit 1; }
[ -f "$images" ] || { echo "missing $images" >&2; exit 1; }
[ "${3:-}" = "--check" ] && exit 0

# Objects belong to the business's role, also for a dump taken on an on-site installation (owner "pos").
pg_restore --clean --if-exists --no-owner --role="$role" --exit-on-error --single-transaction \
	--dbname="$role" "$dump"
mkdir -p "/images/$code"
find "/images/$code" -mindepth 1 -delete
tar -xzf "$images" -C "/images/$code"
echo "restored paynash-$code-$stamp"
