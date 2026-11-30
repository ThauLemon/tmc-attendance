# Chạy các kịch bản chaos cho demo M2.
# Yêu cầu: Docker Compose đang chạy trong thư mục root của repo.

param(
    [ValidateSet("disconnect-rabbitmq", "kill-kiosk")]
    [Parameter(Mandatory = $true)]
    [string]$Action,

    [int]$RecoverySeconds = 10,
    [ValidateSet("kiosk-1", "kiosk-2")]
    [string]$Kiosk = "kiosk-1"
)

$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

switch ($Action) {
    "disconnect-rabbitmq" {
        Write-Host "Giả lập mất WAN bằng cách dừng RabbitMQ..."
        docker compose -f infra/docker-compose.yml stop rabbitmq
        Write-Host "RabbitMQ đã dừng trong $RecoverySeconds giây..."
        Start-Sleep -Seconds $RecoverySeconds
        docker compose -f infra/docker-compose.yml start rabbitmq
        Write-Host "Đã khởi động lại RabbitMQ."
    }
    "kill-kiosk" {
        Write-Host "Kill $Kiosk để kiểm tra phục hồi transaction..."
        docker compose -f infra/docker-compose.yml kill $Kiosk
        Write-Host "Đã kill $Kiosk; khởi động lại sau $RecoverySeconds giây..."
        Start-Sleep -Seconds $RecoverySeconds
        docker compose -f infra/docker-compose.yml start $Kiosk
        Write-Host "Đã khởi động lại $Kiosk."
    }
}
