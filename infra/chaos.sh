#!/usr/bin/env sh
set -eu

# Kịch bản chaos cho demo M2. Docker Compose phải đang chạy.
#   ./infra/chaos.sh wan-down                 # cắt "WAN": tách RabbitMQ khỏi mạng
#   ./infra/chaos.sh wan-up                   # nối lại
#   ./infra/chaos.sh cut-wan [giây]           # cắt rồi tự nối lại
#   ./infra/chaos.sh stop-rabbitmq [giây]     # dừng hẳn broker rồi bật lại
#   ./infra/chaos.sh kill-kiosk [kiosk-1|kiosk-2] [giây]

cd "$(dirname "$0")/.."
COMPOSE="infra/docker-compose.yml"
NETWORK="tmc-attendance_default"

rabbit() { docker compose -f "$COMPOSE" ps -q rabbitmq; }
wan_down() {
  docker network disconnect "$NETWORK" "$(rabbit)"
  echo "Đã cắt WAN: RabbitMQ không còn trong mạng."
}
wan_up() {
  docker network connect --alias rabbitmq "$NETWORK" "$(rabbit)"
  echo "Đã nối lại WAN. Kiosk sẽ đẩy bản ghi tồn sau lượt backoff kế tiếp."
}

action="${1:-}"
case "$action" in
  wan-down) wan_down ;;
  wan-up) wan_up ;;
  cut-wan)
    wan_down
    sleep "${2:-10}"
    wan_up
    ;;
  stop-rabbitmq)
    recovery="${2:-10}"
    docker compose -f "$COMPOSE" stop rabbitmq
    echo "RabbitMQ đã dừng trong ${recovery} giây..."
    sleep "$recovery"
    docker compose -f "$COMPOSE" start rabbitmq
    ;;
  kill-kiosk)
    kiosk="${2:-kiosk-1}"
    recovery="${3:-10}"
    docker compose -f "$COMPOSE" kill "$kiosk"
    echo "Đã kill $kiosk; khởi động lại sau ${recovery} giây..."
    sleep "$recovery"
    docker compose -f "$COMPOSE" start "$kiosk"
    ;;
  *)
    sed -n '4,9p' "$0"
    exit 2
    ;;
esac
