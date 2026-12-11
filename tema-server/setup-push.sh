#!/bin/bash
# TEMA: push notifications. Sygnal receives "you have something new" from Synapse and passes it to Firebase.
set -e
cd /opt/matrix
KEY=sygnal/service_account.json
if [ ! -s "$KEY" ] || ! python3 -m json.tool "$KEY" >/dev/null 2>&1; then
  echo "!! Нет файла ключа $KEY или он повреждён. Сначала вставьте ключ Firebase (шаг 1)."
  exit 1
fi
grep -q '"tema-53655"' "$KEY" || { echo "!! Этот ключ не от проекта tema-53655"; exit 1; }
chmod 600 "$KEY"
cp compose.yml compose.yml.bak-push
cp Caddyfile Caddyfile.bak-push

cat > sygnal/sygnal.yaml <<'EOF'
http:
  bind_addresses: ['0.0.0.0']
  port: 5000
log:
  setup:
    version: 1
    formatters:
      normal:
        format: "%(asctime)s [%(levelname)s] %(name)s: %(message)s"
    handlers:
      stderr:
        class: "logging.StreamHandler"
        formatter: "normal"
        stream: "ext://sys.stderr"
    root:
      handlers: ["stderr"]
      level: "INFO"
  access:
    x_forwarded_for: true
apps:
  im.vector.app.android:
    type: gcm
    api_version: v1
    project_id: tema-53655
    service_account_file: /sygnal/service_account.json
EOF

if ! grep -q "^  sygnal:" compose.yml; then
  echo "== Добавляю Sygnal"
  python3 - <<'PY'
p='compose.yml'; s=open(p).read()
block='''  sygnal:
    image: matrixdotorg/sygnal:latest
    restart: unless-stopped
    environment:
      SYGNAL_CONF: /sygnal/sygnal.yaml
    volumes:
      - ./sygnal:/sygnal
'''
i=s.index('\nvolumes:')
s=s[:i+1]+block+s[i+1:]
open(p,'w').write(s)
PY
fi

if ! grep -q "_matrix/push" Caddyfile; then
  echo "== Направляю push на Sygnal"
  sed -i 's#^  reverse_proxy /_matrix/\* synapse:8008#  reverse_proxy /_matrix/push/* sygnal:5000\n  reverse_proxy /_matrix/* synapse:8008#' Caddyfile
fi

docker compose up -d
docker compose restart caddy
sleep 15
docker compose ps sygnal
echo
curl -s -o /dev/null -w "push: %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"notification":{"devices":[]}}' https://77-216-202-188.sslip.io/_matrix/push/v1/notify
echo "== ГОТОВО. Пришли скрин."
