#!/bin/sh
set -eu
cd "$(dirname "$0")"

install -d -m 0755 /opt/ages-of-siege
install -m 0644 relay.mjs lobby.mjs scores.mjs /opt/ages-of-siege/
install -d -m 0700 /etc/ages-of-siege
env_file=/etc/ages-of-siege/relay.env
umask 077
touch "$env_file"
chmod 0600 "$env_file"
for key_name in AGES_OF_SIEGE_HOST_KEY AGES_OF_SIEGE_LOBBY_KEY; do
    if ! grep -q "^${key_name}=" "$env_file"; then
        key=$(node -e 'process.stdout.write(require("node:crypto").randomBytes(32).toString("hex"))')
        printf '%s=%s\n' "$key_name" "$key" >> "$env_file"
    fi
done

# The relay and the game server share this key; the keeper's page uses it to manage the leaderboards.
admin_env=/etc/ages-of-siege/admin.env
if [ ! -s "$admin_env" ]; then
    printf 'AOS_ADMIN_KEY=%s\n' "$(node -e 'process.stdout.write(require("node:crypto").randomBytes(32).toString("hex"))')" > "$admin_env"
fi
chmod 0600 "$admin_env"

install -m 0644 ages-of-siege-relay.service /etc/systemd/system/ages-of-siege-relay.service
systemctl daemon-reload
systemctl enable ages-of-siege-relay.service
systemctl restart ages-of-siege-relay.service
systemctl is-active ages-of-siege-relay.service
