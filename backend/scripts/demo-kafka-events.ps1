<#
.SYNOPSIS
    Publish demo events directly into SmartHome Kafka topics for API and WebSocket testing.

.DESCRIPTION
    Sends JSON payloads matching TbTelemetryEvent, TbLifecycleEvent, and SecurityAlertEvent
    directly to Kafka via `docker exec` into the `smarthome-kafka` container.

    NOTE: At least one of -TbDeviceId or -TbDeviceName must match a provisioned device in
    the backend `devices` table, otherwise consumers will ignore the event.

.EXAMPLE
    .\scripts\demo-kafka-events.ps1 -TbDeviceId "<TB_DEVICE_UUID>" -Mode all

.EXAMPLE
    .\scripts\demo-kafka-events.ps1 -TbDeviceName "SN-ENV-001" -Mode stream -IntervalSec 2 -Count 10

.EXAMPLE
    .\scripts\demo-kafka-events.ps1 -TbDeviceId "<TB_DEVICE_UUID>" -Mode lifecycle -LifecycleType DISCONNECT_EVENT

.EXAMPLE
    .\scripts\demo-kafka-events.ps1 -TbDeviceId "<TB_DEVICE_UUID>" -Mode alert -AlertType INTRUSION_MOTION -Severity CRITICAL -Message "Motion at front door"
#>
param(
    [string]$TbDeviceId = "",
    [string]$TbDeviceName = "",
    [ValidateSet("telemetry", "lifecycle", "alert", "all", "stream")]
    [string]$Mode = "all",
    [int]$IntervalSec = 2,
    [int]$Count = 10,
    [ValidateSet("CONNECT_EVENT", "DISCONNECT_EVENT", "ACTIVITY_EVENT", "INACTIVITY_EVENT")]
    [string]$LifecycleType = "CONNECT_EVENT",
    [ValidateSet("INTRUSION_MOTION", "ALARM_TRIGGERED", "DEVICE_OFFLINE")]
    [string]$AlertType = "INTRUSION_MOTION",
    [ValidateSet("CRITICAL", "WARNING", "INFO")]
    [string]$Severity = "CRITICAL",
    [string]$Message = "Demo security alert triggered",
    [string]$KafkaContainer = "smarthome-kafka",
    [string]$BootstrapServer = "localhost:9092"
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($TbDeviceId) -and [string]::IsNullOrWhiteSpace($TbDeviceName)) {
    throw "Please provide at least one of -TbDeviceId or -TbDeviceName matching a device in the backend DB."
}

$MessageKey = if (-not [string]::IsNullOrWhiteSpace($TbDeviceId)) { $TbDeviceId.Trim() } else { $TbDeviceName.Trim() }
$DeviceIdVal = if (-not [string]::IsNullOrWhiteSpace($TbDeviceId)) { $TbDeviceId.Trim() } else { $null }
$DeviceNameVal = if (-not [string]::IsNullOrWhiteSpace($TbDeviceName)) { $TbDeviceName.Trim() } else { $null }

function Send-KafkaMessage {
    param(
        [Parameter(Mandatory = $true)][string]$Topic,
        [Parameter(Mandatory = $true)][string]$Key,
        [Parameter(Mandatory = $true)][string]$JsonPayload
    )

    $line = "$Key|$JsonPayload"
    Write-Host "[$Topic] key=$Key -> $JsonPayload" -ForegroundColor Cyan
    $line | docker exec -i $KafkaContainer /opt/kafka/bin/kafka-console-producer.sh `
        --bootstrap-server $BootstrapServer `
        --topic $Topic `
        --property "parse.key=true" `
        --property "key.separator=|"
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to publish message to Kafka topic '$Topic' (exit code $LASTEXITCODE)."
    }
}

function Send-DemoTelemetry {
    param([int]$Index = 0)

    $ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    $temp = [Math]::Round(26.5 + ($Index % 5) * 0.6 + (Get-Random -Minimum -3 -Maximum 4) * 0.1, 2)
    $humidity = [Math]::Round(60.0 + ($Index % 4) * 1.5 + (Get-Random -Minimum -5 -Maximum 6) * 0.1, 1)
    $lightLux = [Math]::Round(120.0 + ($Index % 6) * 25.0, 1)
    $lampOn = ($Index % 2) -eq 0

    $payload = [ordered]@{
        schema_version = 1
        event_id       = "demo-tel-$ts-$Index"
        msg_type       = "POST_TELEMETRY_REQUEST"
        tb_device_id   = $DeviceIdVal
        tb_device_name = $DeviceNameVal
        ts             = $ts
        values         = [ordered]@{
            temperature_c = $temp
            humidity_pct  = $humidity
            light_lux     = $lightLux
            lamp_on       = $lampOn
        }
    } | ConvertTo-Json -Compress -Depth 4

    Send-KafkaMessage -Topic "smarthome.tb.telemetry" -Key $MessageKey -JsonPayload $payload
}

function Send-DemoLifecycle {
    $ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    $payload = [ordered]@{
        schema_version = 1
        event_id       = "demo-life-$ts-$LifecycleType"
        msg_type       = $LifecycleType
        tb_device_id   = $DeviceIdVal
        tb_device_name = $DeviceNameVal
        ts             = $ts
    } | ConvertTo-Json -Compress -Depth 3

    Send-KafkaMessage -Topic "smarthome.tb.lifecycle" -Key $MessageKey -JsonPayload $payload
}

function Send-DemoAlert {
    $ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    $payload = [ordered]@{
        schema_version = 1
        alert_id       = $null
        home_id        = $null
        tb_device_id   = $DeviceIdVal
        tb_device_name = $DeviceNameVal
        alert_type     = $AlertType
        severity       = $Severity
        message        = $Message
        raw_context    = [ordered]@{
            source          = "demo-script"
            motion_detected = ($AlertType -eq "INTRUSION_MOTION")
        }
        ts             = $ts
    } | ConvertTo-Json -Compress -Depth 4

    Send-KafkaMessage -Topic "smarthome.security.alerts" -Key $MessageKey -JsonPayload $payload
}

switch ($Mode) {
    "telemetry" {
        Send-DemoTelemetry -Index 0
    }
    "lifecycle" {
        Send-DemoLifecycle
    }
    "alert" {
        Send-DemoAlert
    }
    "all" {
        Send-DemoLifecycle
        Send-DemoTelemetry -Index 0
        Send-DemoAlert
    }
    "stream" {
        if ($IntervalSec -lt 1) {
            throw "-IntervalSec must be >= 1."
        }
        $i = 0
        Write-Host "Streaming telemetry every ${IntervalSec}s (Count=$Count, 0=infinite). Press Ctrl+C to stop." -ForegroundColor Green
        while ($Count -eq 0 -or $i -lt $Count) {
            Send-DemoTelemetry -Index $i
            $i++
            if ($Count -eq 0 -or $i -lt $Count) {
                Start-Sleep -Seconds $IntervalSec
            }
        }
    }
}

Write-Host "Done." -ForegroundColor Green
