# Kịch bản chaos cho demo M2. Chạy từ bất kỳ đâu, Docker Compose phải đang chạy.
#
#   ./infra/chaos.ps1 -Action wan-down              # cắt "WAN": tách RabbitMQ khỏi mạng, kiosk vẫn mở cổng
#   ./infra/chaos.ps1 -Action wan-up                # nối lại, kiosk tự đẩy bản ghi tồn lên trung tâm
#   ./infra/chaos.ps1 -Action cut-wan -RecoverySeconds 30   # cắt rồi tự nối lại sau N giây
#   ./infra/chaos.ps1 -Action stop-rabbitmq -RecoverySeconds 10   # dừng hẳn broker rồi bật lại
#   ./infra/chaos.ps1 -Action kill-kiosk -Kiosk kiosk-1 -RecoverySeconds 10   # kill giữa giao dịch

param(
    [ValidateSet("wan-down", "wan-up", "cut-wan", "stop-rabbitmq", "kill-kiosk")]
    [Parameter(Mandatory = $true)]
    [string]$Action,

    [int]$RecoverySeconds = 10,
    [ValidateSet("kiosk-1", "kiosk-2")]
    [string]$Kiosk = "kiosk-1"
)

$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

$Compose = "infra/docker-compose.yml"
$Network = "tmc-attendance_default"

function Get-RabbitContainer {
    (docker compose -f $Compose ps -q rabbitmq).Trim()
}

function Disconnect-Wan {
    $id = Get-RabbitContainer
    docker network disconnect $Network $id
    Write-Host "Đã cắt WAN: RabbitMQ không còn trong mạng. Quét thử ở http://localhost:8082 và xem /api/sync/status."
}

function Connect-Wan {
    $id = Get-RabbitContainer
    # Giữ alias 'rabbitmq' để kiosk và attendance-service kết nối lại được.
    docker network connect --alias rabbitmq $Network $id
    Write-Host "Đã nối lại WAN. Kiosk sẽ đẩy bản ghi tồn sau lượt backoff kế tiếp (tối đa 60 giây)."
}

switch ($Action) {
    "wan-down" { Disconnect-Wan }
    "wan-up" { Connect-Wan }
    "cut-wan" {
        Disconnect-Wan
        Start-Sleep -Seconds $RecoverySeconds
        Connect-Wan
    }
    "stop-rabbitmq" {
        docker compose -f $Compose stop rabbitmq
        Write-Host "RabbitMQ đã dừng trong $RecoverySeconds giây..."
        Start-Sleep -Seconds $RecoverySeconds
        docker compose -f $Compose start rabbitmq
        Write-Host "Đã khởi động lại RabbitMQ."
    }
    "kill-kiosk" {
        docker compose -f $Compose kill $Kiosk
        Write-Host "Đã kill $Kiosk; khởi động lại sau $RecoverySeconds giây..."
        Start-Sleep -Seconds $RecoverySeconds
        docker compose -f $Compose start $Kiosk
        Write-Host "Đã khởi động lại $Kiosk. PendingTransactionRecovery sẽ đối soát giao dịch dở dang."
    }
}
