#!/bin/sh
# Installs the Kotlin game server next to the relay. Run from a folder that contains:
#   ages-of-siege-game/   (copied from gameserver/build/install/ages-of-siege-game)
#   ages-of-siege-game.service
set -eu
cd "$(dirname "$0")"

command -v java >/dev/null || { echo "Java 11+ is required (sudo apt install openjdk-17-jre-headless)"; exit 1; }
rm -rf /opt/ages-of-siege-game.new
cp -r ages-of-siege-game /opt/ages-of-siege-game.new
# The service runs as an unprivileged dynamic user: everything must be world-readable.
chown -R root:root /opt/ages-of-siege-game.new
chmod -R u=rwX,go=rX /opt/ages-of-siege-game.new
chmod 0755 /opt/ages-of-siege-game.new/bin/ages-of-siege-game
rm -rf /opt/ages-of-siege-game.old
[ -d /opt/ages-of-siege-game ] && mv /opt/ages-of-siege-game /opt/ages-of-siege-game.old
mv /opt/ages-of-siege-game.new /opt/ages-of-siege-game

install -m 0644 ages-of-siege-game.service /etc/systemd/system/ages-of-siege-game.service
systemctl daemon-reload
systemctl enable ages-of-siege-game.service
systemctl restart ages-of-siege-game.service
sleep 4
systemctl is-active ages-of-siege-game.service
