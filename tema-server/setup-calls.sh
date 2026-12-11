#!/bin/bash
# TEMA: turns on voice and video calls on the server (LiveKit + lk-jwt-service).
# Run on the server: curl -fsSL <raw url> | bash
set -e
cd /opt/matrix
echo "== Сохраняю копии файлов (.bak)"
cp compose.yml compose.yml.bak
cp Caddyfile Caddyfile.bak
cp data/homeserver.yaml data/homeserver.yaml.bak

if [ ! -f .env ]; then
  echo "== Создаю секретный ключ для звонков (остаётся только на сервере)"
  printf "LK_KEY=tema%s\nLK_SECRET=%s\n" "$(openssl rand -hex 4)" "$(openssl rand -hex 32)" > .env
fi
chmod 600 .env

cat > livekit.yaml <<'EOF'
port: 7880
bind_addresses:
  - ""
rtc:
  tcp_port: 7881
  port_range_start: 50100
  port_range_end: 50200
  use_external_ip: false
  node_ip: 77.216.202.188
room:
  auto_create: false
logging:
  level: info
EOF

cat > compose.yml <<'EOF'
services:
  synapse:
    image: matrixdotorg/synapse:latest
    restart: unless-stopped
    volumes:
      - ./data:/data
  caddy:
    image: caddy:2
    restart: unless-stopped
    ports:
      - "80:80"
      - "443:443"
    volumes:
      - ./Caddyfile:/etc/caddy/Caddyfile
      - caddy_data:/data
  livekit:
    image: livekit/livekit-server:latest
    restart: unless-stopped
    command: --config /etc/livekit.yaml
    environment:
      LIVEKIT_KEYS: "${LK_KEY}: ${LK_SECRET}"
    ports:
      - "7881:7881"
      - "50100-50200:50100-50200/udp"
    volumes:
      - ./livekit.yaml:/etc/livekit.yaml
  lk-jwt:
    image: ghcr.io/element-hq/lk-jwt-service:latest
    restart: unless-stopped
    environment:
      LIVEKIT_JWT_BIND: ":8080"
      LIVEKIT_JWT_PORT: "8080"
      LIVEKIT_URL: "wss://77-216-202-188.sslip.io/livekit/sfu"
      LIVEKIT_KEY: "${LK_KEY}"
      LIVEKIT_SECRET: "${LK_SECRET}"
      LIVEKIT_FULL_ACCESS_HOMESERVERS: "77-216-202-188.sslip.io"
      LIVEKIT_LOCAL_HOMESERVERS: "77-216-202-188.sslip.io"
volumes:
  caddy_data:
EOF

cat > Caddyfile <<'EOF'
77-216-202-188.sslip.io {
  header /.well-known/matrix/* Content-Type application/json
  header /.well-known/matrix/* Access-Control-Allow-Origin *
  respond /.well-known/matrix/server `{"m.server":"77-216-202-188.sslip.io:443"}`
  respond /.well-known/matrix/client `{"m.homeserver":{"base_url":"https://77-216-202-188.sslip.io"},"org.matrix.msc4143.rtc_foci":[{"type":"livekit","livekit_service_url":"https://77-216-202-188.sslip.io/livekit/jwt"}]}`
  handle_path /livekit/jwt/* {
    reverse_proxy lk-jwt:8080
  }
  handle_path /livekit/sfu/* {
    reverse_proxy livekit:7880
  }
  reverse_proxy /_matrix/* synapse:8008
  reverse_proxy /_synapse/client/* synapse:8008
}
EOF

if ! grep -q "msc4140_enabled" data/homeserver.yaml; then
  echo "== Включаю настройки звонков в Synapse"
  cat >> data/homeserver.yaml <<'EOF'
experimental_features:
  msc3266_enabled: true
  msc4222_enabled: true
  msc4140_enabled: true
max_event_delay_duration: 24h
rc_message:
  per_second: 0.5
  burst_count: 30
rc_delayed_event_mgmt:
  per_second: 1
  burst_count: 20
EOF
fi

if command -v ufw >/dev/null && ufw status | grep -q "Status: active"; then
  echo "== Открываю порты для звонков"
  ufw allow 7881/tcp
  ufw allow 50100:50200/udp
fi

echo "== Запускаю (1-2 минуты)"
docker compose up -d
docker compose restart synapse caddy
sleep 20
docker compose ps
echo
echo "== ГОТОВО. Пришли скрин этой таблицы."
