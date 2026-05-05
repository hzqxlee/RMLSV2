#!/bin/bash
# Push local RMSV2 code to staging server (ubuntu@www.cmuzi.com) and rebuild the
# selected tier. Designed for Git Bash on Windows where rsync is not available —
# uses tar-over-ssh for transfer.
#
# Usage:
#   deploy/sync-to-cmuzi.sh              # push all tiers, rebuild everything
#   deploy/sync-to-cmuzi.sh back         # only rebuild + restart backend
#   deploy/sync-to-cmuzi.sh front        # only rebuild admin-web + reload nginx
#   deploy/sync-to-cmuzi.sh ai           # only restart ai-service
#   deploy/sync-to-cmuzi.sh --no-push X  # skip pushing code, only rebuild tier X
#   deploy/sync-to-cmuzi.sh --no-backup  # skip the DB snapshot (faster iterations)
#
# On every deploy that touches `back`/`all` we snapshot the H2 file to
# /home/ubuntu/rms-backups/ and prune to the most recent 7 copies. The HTTP
# smoke test at the end hits /api/auth/login to confirm the backend is actually
# serving requests, not just bound to the port.

set -euo pipefail

HOST=ubuntu@www.cmuzi.com
PORT=8022
KEY="${HOME}/.ssh/id_ed25519"
SSH="ssh -p ${PORT} -i ${KEY} -o IdentitiesOnly=yes -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null ${HOST}"

PUSH=1
BACKUP=1
TARGET=all
for arg in "$@"; do
  case "$arg" in
    --no-push) PUSH=0 ;;
    --no-backup) BACKUP=0 ;;
    back|front|ai|all) TARGET="$arg" ;;
    *) echo "unknown arg: $arg"; exit 2 ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$ROOT"

# ---------- 1. DB 备份(仅当这次会重启 backend 时才做)----------
if [ "$BACKUP" = 1 ] && { [ "$TARGET" = "back" ] || [ "$TARGET" = "all" ]; }; then
  echo "[0/4] snapshot H2 db → /home/ubuntu/rms-backups/"
  $SSH '
    set -e
    mkdir -p /home/ubuntu/rms-backups
    STAMP=$(date +%Y%m%d-%H%M%S)
    if [ -f /home/ubuntu/rms-data/rmsv2.mv.db ]; then
      cp /home/ubuntu/rms-data/rmsv2.mv.db /home/ubuntu/rms-backups/rmsv2-${STAMP}.mv.db
      echo "  snapshot: rmsv2-${STAMP}.mv.db ($(stat -c%s /home/ubuntu/rms-backups/rmsv2-${STAMP}.mv.db) bytes)"
      # 只保留最近 7 份
      ls -1t /home/ubuntu/rms-backups/rmsv2-*.mv.db 2>/dev/null | tail -n +8 | xargs -r rm -v
    else
      echo "  (no rmsv2.mv.db yet, skip)"
    fi
  '
fi

# ---------- 2. 推代码 ----------
if [ "$PUSH" = 1 ]; then
  echo "[1/4] push code → $HOST:/home/ubuntu/rmsv2"
  tar czf - \
    --exclude=node_modules \
    --exclude=target \
    --exclude=dist \
    --exclude=.venv \
    --exclude=__pycache__ \
    --exclude=.pytest_cache \
    --exclude=.idea \
    --exclude=.vscode \
    --exclude='*.log' \
    --exclude='*.docx' \
    --exclude='*.pdf' \
    --exclude='.DS_Store' \
    . | $SSH 'cd /home/ubuntu/rmsv2 && tar xzf -'
fi

# ---------- 3. 重建 + 重启 ----------
echo "[2/4] rebuild target=$TARGET"
case "$TARGET" in
  back|all)
    $SSH 'cd /home/ubuntu/rmsv2/backend && mvn -q -DskipTests package && systemctl --user restart rms-backend'
    ;;
esac
case "$TARGET" in
  front|all)
    $SSH 'cd /home/ubuntu/rmsv2/admin-web && npm install --no-audit --no-fund --loglevel=error && npm run build && sudo systemctl reload nginx'
    ;;
esac
case "$TARGET" in
  ai|all)
    $SSH 'cd /home/ubuntu/rmsv2/ai-service && .venv/bin/pip install -q -r requirements.txt && systemctl --user restart rms-ai'
    ;;
esac

# ---------- 4. HTTP 冒烟测试 (等到真的 200 为止) ----------
echo "[3/4] HTTP smoke test (waiting for backend to serve)"
$SSH '
  set -e
  # nginx 冒烟:首页必须 200
  STATUS=$(curl -s -o /dev/null -w "%{http_code}" -m 5 http://localhost:5173/)
  echo "  nginx / → HTTP $STATUS"
  [ "$STATUS" = "200" ] || { echo "  nginx NOT serving"; exit 1; }

  # backend 冒烟:/api/auth/login 必须返回合法 JSON(200 或 401,不能 502/连接拒绝)
  for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
    RESP=$(curl -s -o /dev/null -w "%{http_code}" -m 5 \
      -X POST http://localhost:5173/api/auth/login \
      -H "Content-Type: application/json" -d "{\"username\":\"__probe\",\"password\":\"__probe\"}" || true)
    if [ "$RESP" = "200" ]; then
      echo "  backend /api/auth/login → HTTP 200 (served at attempt $i)"
      break
    fi
    sleep 2
  done
  if [ "$RESP" != "200" ]; then
    echo "  backend NOT serving after 24s (last status: $RESP)"
    echo "  最后 20 行 backend 日志:"
    tail -20 /home/ubuntu/rms-logs/backend.log
    exit 1
  fi

  # ai-service 冒烟
  AI_STATUS=$(curl -s -o /dev/null -w "%{http_code}" -m 5 http://127.0.0.1:8000/health || echo "000")
  echo "  ai /health → HTTP $AI_STATUS"
  [ "$AI_STATUS" = "200" ] || echo "  (ai-service not healthy but not blocking deploy)"
'

echo "[4/4] ✅ done. open http://www.cmuzi.com:5173/"
