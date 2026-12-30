#!/bin/sh
# Shows the keeper's page at https://<site>/towerdefense/. Usage: sudo sh install-admin-nginx.sh <site config file>
# The site's https server block gets one include line. If nginx doesn't accept the result, everything is put back.
set -eu
cd "$(dirname "$0")"
site=${1:?Usage: install-admin-nginx.sh /etc/nginx/sites-available/<site>}
nginx=/usr/sbin/nginx
line='include /etc/nginx/snippets/ages-of-siege-admin.conf;'

backup="/root/nginx-before-ages-of-siege-admin-$(date +%Y%m%d-%H%M%S).conf"
cp -p "$site" "$backup"
install -m 0644 ages-of-siege-admin.nginx.conf /etc/nginx/snippets/ages-of-siege-admin.conf
install -m 0644 ages-of-siege-admin-limits.nginx.conf /etc/nginx/conf.d/ages-of-siege-admin-limits.conf
if ! grep -qF "$line" "$site"; then
    anchor='include /etc/nginx/snippets/home-control.conf;'
    [ "$(grep -cF "$anchor" "$site")" = 1 ] || { echo "Add this line to the https server block by hand: $line"; exit 1; }
    sed -i "s|^\([[:space:]]*\)$anchor|&\n\1$line|" "$site"
fi
if ! $nginx -t; then
    cat "$backup" > "$site"
    rm -f /etc/nginx/snippets/ages-of-siege-admin.conf /etc/nginx/conf.d/ages-of-siege-admin-limits.conf
    echo "nginx refused the change; the old configuration is back"
    exit 1
fi
systemctl reload nginx
echo "Backup of the site: $backup"
