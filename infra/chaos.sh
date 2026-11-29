#!/usr/bin/env sh
set -eu

# Chạy tại root repo: ./infra/chaos.sh disconnect-rabbitmq [giây]
# hoặc: ./infra/chaos.sh kill-kiosk [kiosk-1|kiosk-2] [giây]

cd "$(dirname "$0")/.."

action="${1:-}"
case "$action" in
  disconnect-rabbitmq)
    recovery="${2:-10}"
    echo "Giả lập mất WAN bằng cách dừng RabbitMQ..."
    docker compose -f infra/docker-compose.yml stop rabbitmq
    echo "RabbitMQ đã dừng trong ${recovery} giây..."
    sleep "$recovery"
    docker compose -f infra/docker-compose.yml start rabbitmq
    echo "Đã khởi động lại RabbitMQ."
    ;;
  kill-kiosk)
    kiosk="${2:-kiosk-1}"
    recovery="${3:-10}"
    echo "Kill $kiosk để kiểm tra phục hồi transaction..."
    docker compose -f infra/docker-compose.yml kill "$kiosk"
    echo "Đã kill $kiosk; khởi động lại sau ${recovery} giây..."
    sleep "$recovery"
    docker compose -f infra/docker-compose.yml start "$kiosk"
    echo "Đã khởi động lại $kiosk."
    ;;
  *)
    echo "Cách dùng:"
    echo "  ./infra/chaos.sh disconnect-rabbitmq [giây]"
    echo "  ./infra/chaos.sh kill-kiosk [kiosk-1|kiosk-2] [giây]"
    exit 2
    ;;
esac
