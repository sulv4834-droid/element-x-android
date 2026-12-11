#!/bin/bash
# TEMA: lets users claim a @username and be listed for people search (room aliases + room directory).
set -e
cd /opt/matrix
cp data/homeserver.yaml data/homeserver.yaml.bak-search
if ! grep -q "^room_list_publication_rules" data/homeserver.yaml; then
  echo "== Разрешаю @юзеры и поиск людей"
  cat >> data/homeserver.yaml <<'EOF'
alias_creation_rules:
  - user_id: "*"
    alias: "*"
    room_id: "*"
    action: allow
room_list_publication_rules:
  - user_id: "*"
    alias: "*"
    room_id: "*"
    action: allow
EOF
fi
docker compose restart synapse
sleep 15
docker compose ps synapse
echo
echo "== ГОТОВО. Пришли скрин."
