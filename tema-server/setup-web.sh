#!/bin/bash
# TEMA: web version. Element Web, named TEMA, at https://web.77-216-202-188.sslip.io, served by Caddy.
set -e
cd /opt/matrix
WEB=web.77-216-202-188.sslip.io
HS=77-216-202-188.sslip.io

echo "== Ищу последнюю версию Element Web"
URL=$(curl -fsSL https://api.github.com/repos/element-hq/element-web/releases/latest | python3 -c '
import json,sys
r=json.load(sys.stdin)
print(next(a["browser_download_url"] for a in r["assets"] if a["name"].endswith(".tar.gz") and not a["name"].endswith(".asc")))')
echo "   $URL"
curl -fsSL "$URL" -o /tmp/element-web.tar.gz
rm -rf element-web.new && mkdir element-web.new
tar -xzf /tmp/element-web.tar.gz -C element-web.new --strip-components=1
rm -f /tmp/element-web.tar.gz

echo "== Настраиваю: сервер $HS, название TEMA"
cat > element-web.new/config.json <<EOF
{
  "default_server_config": {
    "m.homeserver": { "base_url": "https://$HS", "server_name": "$HS" }
  },
  "disable_custom_urls": true,
  "disable_guests": true,
  "brand": "TEMA",
  "room_directory": { "servers": ["$HS"] },
  "show_labs_settings": false,
  "integrations_ui_url": "",
  "integrations_rest_url": "",
  "integrations_widgets_urls": [],
  "setting_defaults": { "UIFeature.feedback": false }
}
EOF
sed -i 's#<title>Element</title>#<title>TEMA</title>#' element-web.new/index.html
[ -f element-web.new/manifest.json ] && sed -i 's#"name": *"Element"#"name": "TEMA"#; s#"short_name": *"Element"#"short_name": "TEMA"#' element-web.new/manifest.json
rm -rf element-web.old; [ -d element-web ] && mv element-web element-web.old
mv element-web.new element-web

cp compose.yml compose.yml.bak-web
cp Caddyfile Caddyfile.bak-web

if ! grep -q "/srv/element-web" compose.yml; then
  echo "== Даю Caddy доступ к файлам сайта"
  python3 - <<'PY'
p='compose.yml'; s=open(p).read()
a='      - ./Caddyfile:/etc/caddy/Caddyfile\n'
assert a in s, 'no Caddyfile volume in compose.yml'
s=s.replace(a, a+'      - ./element-web:/srv/element-web:ro\n', 1)
open(p,'w').write(s)
PY
fi

if ! grep -q "^$WEB" Caddyfile; then
  echo "== Добавляю адрес $WEB в Caddy"
  cat >> Caddyfile <<EOF

$WEB {
  encode zstd gzip
  root * /srv/element-web
  file_server
  header {
    X-Frame-Options SAMEORIGIN
    X-Content-Type-Options nosniff
    Content-Security-Policy "frame-ancestors 'self'"
  }
  @fresh path / /index.html /config.json /version /i18n/*
  header @fresh Cache-Control "no-cache"
}
EOF
fi

docker compose up -d caddy
sleep 25
echo
curl -s -o /dev/null -w "web: %{http_code}\n" https://$WEB/config.json || echo "web: ещё нет (сертификат может получаться до минуты, повторите проверку)"
echo -n "регистрация на сервере: "; grep -E "^enable_registration:" data/homeserver.yaml || echo "не указана (значит выключена)"
echo "== ГОТОВО. Открой https://$WEB и пришли скрин."
