#!/usr/bin/env bash
set -euo pipefail

TB_DEVICE_ID=""
TB_DEVICE_NAME=""
MODE="all"
INTERVAL_SEC=2
COUNT=10
LIFECYCLE_TYPE="CONNECT_EVENT"
ALERT_TYPE="INTRUSION_MOTION"
SEVERITY="CRITICAL"
MESSAGE="Demo security alert triggered"
KAFKA_CONTAINER="smarthome-kafka"
BOOTSTRAP_SERVER="localhost:9092"

usage() {
  cat <<'EOF'
Usage: ./scripts/demo-kafka-events.sh [options]

Publish demo events directly into SmartHome Kafka topics for API and WebSocket testing.
At least one of --tb-device-id or --tb-device-name must match a device in the backend DB.

Options:
  --tb-device-id ID        ThingsBoard device UUID (tb_device_id)
  --tb-device-name NAME    ThingsBoard device name / serial number (tb_device_name)
  --mode MODE              telemetry | lifecycle | alert | all | stream (default: all)
  --interval SEC           Interval seconds for stream mode (default: 2)
  --count N                Number of events in stream mode; 0 = infinite (default: 10)
  --lifecycle-type TYPE    CONNECT_EVENT | DISCONNECT_EVENT | ACTIVITY_EVENT | INACTIVITY_EVENT (default: CONNECT_EVENT)
  --alert-type TYPE        INTRUSION_MOTION | ALARM_TRIGGERED | DEVICE_OFFLINE (default: INTRUSION_MOTION)
  --severity LEVEL         CRITICAL | WARNING | INFO (default: CRITICAL)
  --message TEXT           Alert message text (default: "Demo security alert triggered")
  --kafka-container NAME   Docker Kafka container name (default: smarthome-kafka)
  --bootstrap-server HOST  Kafka bootstrap server inside container (default: localhost:9092)
  -h, --help               Show this help message

Examples:
  ./scripts/demo-kafka-events.sh --tb-device-id "<TB_DEVICE_UUID>" --mode all
  ./scripts/demo-kafka-events.sh --tb-device-name "SN-ENV-001" --mode stream --interval 2 --count 10
  ./scripts/demo-kafka-events.sh --tb-device-id "<TB_DEVICE_UUID>" --mode lifecycle --lifecycle-type DISCONNECT_EVENT
  ./scripts/demo-kafka-events.sh --tb-device-id "<TB_DEVICE_UUID>" --mode alert --alert-type INTRUSION_MOTION --severity CRITICAL
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --tb-device-id)
      TB_DEVICE_ID="$2"
      shift 2
      ;;
    --tb-device-name)
      TB_DEVICE_NAME="$2"
      shift 2
      ;;
    --mode)
      MODE="$2"
      shift 2
      ;;
    --interval)
      INTERVAL_SEC="$2"
      shift 2
      ;;
    --count)
      COUNT="$2"
      shift 2
      ;;
    --lifecycle-type)
      LIFECYCLE_TYPE="$2"
      shift 2
      ;;
    --alert-type)
      ALERT_TYPE="$2"
      shift 2
      ;;
    --severity)
      SEVERITY="$2"
      shift 2
      ;;
    --message)
      MESSAGE="$2"
      shift 2
      ;;
    --kafka-container)
      KAFKA_CONTAINER="$2"
      shift 2
      ;;
    --bootstrap-server)
      BOOTSTRAP_SERVER="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

if [[ -z "$TB_DEVICE_ID" && -z "$TB_DEVICE_NAME" ]]; then
  echo "Error: provide at least one of --tb-device-id or --tb-device-name." >&2
  exit 1
fi

case "$MODE" in
  telemetry|lifecycle|alert|all|stream) ;;
  *) echo "Error: invalid --mode '$MODE'." >&2; exit 1 ;;
esac

case "$LIFECYCLE_TYPE" in
  CONNECT_EVENT|DISCONNECT_EVENT|ACTIVITY_EVENT|INACTIVITY_EVENT) ;;
  *) echo "Error: invalid --lifecycle-type '$LIFECYCLE_TYPE'." >&2; exit 1 ;;
esac

case "$ALERT_TYPE" in
  INTRUSION_MOTION|ALARM_TRIGGERED|DEVICE_OFFLINE) ;;
  *) echo "Error: invalid --alert-type '$ALERT_TYPE'." >&2; exit 1 ;;
esac

case "$SEVERITY" in
  CRITICAL|WARNING|INFO) ;;
  *) echo "Error: invalid --severity '$SEVERITY'." >&2; exit 1 ;;
esac

if [[ -n "$TB_DEVICE_ID" ]]; then
  MSG_KEY="$TB_DEVICE_ID"
else
  MSG_KEY="$TB_DEVICE_NAME"
fi

json_escape() {
  local s="$1"
  s="${s//\\/\\\\}"
  s="${s//\"/\\\"}"
  s="${s//$'\n'/\\n}"
  s="${s//$'\r'/\\r}"
  s="${s//$'\t'/\\t}"
  printf '%s' "$s"
}

json_str_or_null() {
  if [[ -z "$1" ]]; then
    printf 'null'
  else
    printf '"%s"' "$(json_escape "$1")"
  fi
}

now_ms() {
  local ts
  ts="$(date +%s%3N 2>/dev/null || true)"
  if [[ "$ts" =~ ^[0-9]+$ ]]; then
    printf '%s' "$ts"
  else
    printf '%s000' "$(date +%s)"
  fi
}

send_kafka_message() {
  local topic="$1"
  local key="$2"
  local payload="$3"

  echo "[$topic] key=$key -> $payload"
  printf '%s|%s\n' "$key" "$payload" | docker exec -i "$KAFKA_CONTAINER" \
    /opt/kafka/bin/kafka-console-producer.sh \
    --bootstrap-server "$BOOTSTRAP_SERVER" \
    --topic "$topic" \
    --property "parse.key=true" \
    --property "key.separator=|"
}

send_demo_telemetry() {
  local idx="${1:-0}"
  local ts temp hum light lamp
  ts="$(now_ms)"
  temp="$(awk -v i="$idx" 'BEGIN { printf "%.2f", 26.5 + (i % 5) * 0.6 }')"
  hum="$(awk -v i="$idx" 'BEGIN { printf "%.1f", 60.0 + (i % 4) * 1.5 }')"
  light="$(awk -v i="$idx" 'BEGIN { printf "%.1f", 120.0 + (i % 6) * 25.0 }')"
  if (( idx % 2 == 0 )); then lamp="true"; else lamp="false"; fi

  local payload
  payload=$(printf '{"schema_version":1,"event_id":"demo-tel-%s-%s","msg_type":"POST_TELEMETRY_REQUEST","tb_device_id":%s,"tb_device_name":%s,"ts":%s,"values":{"temperature_c":%s,"humidity_pct":%s,"light_lux":%s,"lamp_on":%s}}' \
    "$ts" "$idx" \
    "$(json_str_or_null "$TB_DEVICE_ID")" \
    "$(json_str_or_null "$TB_DEVICE_NAME")" \
    "$ts" "$temp" "$hum" "$light" "$lamp")

  send_kafka_message "smarthome.tb.telemetry" "$MSG_KEY" "$payload"
}

send_demo_lifecycle() {
  local ts payload
  ts="$(now_ms)"
  payload=$(printf '{"schema_version":1,"event_id":"demo-life-%s-%s","msg_type":"%s","tb_device_id":%s,"tb_device_name":%s,"ts":%s}' \
    "$ts" "$LIFECYCLE_TYPE" "$LIFECYCLE_TYPE" \
    "$(json_str_or_null "$TB_DEVICE_ID")" \
    "$(json_str_or_null "$TB_DEVICE_NAME")" \
    "$ts")

  send_kafka_message "smarthome.tb.lifecycle" "$MSG_KEY" "$payload"
}

send_demo_alert() {
  local ts motion payload
  ts="$(now_ms)"
  if [[ "$ALERT_TYPE" == "INTRUSION_MOTION" ]]; then motion="true"; else motion="false"; fi
  payload=$(printf '{"schema_version":1,"alert_id":null,"home_id":null,"tb_device_id":%s,"tb_device_name":%s,"alert_type":"%s","severity":"%s","message":"%s","raw_context":{"source":"demo-script","motion_detected":%s},"ts":%s}' \
    "$(json_str_or_null "$TB_DEVICE_ID")" \
    "$(json_str_or_null "$TB_DEVICE_NAME")" \
    "$ALERT_TYPE" "$SEVERITY" "$(json_escape "$MESSAGE")" "$motion" "$ts")

  send_kafka_message "smarthome.security.alerts" "$MSG_KEY" "$payload"
}

case "$MODE" in
  telemetry)
    send_demo_telemetry 0
    ;;
  lifecycle)
    send_demo_lifecycle
    ;;
  alert)
    send_demo_alert
    ;;
  all)
    send_demo_lifecycle
    send_demo_telemetry 0
    send_demo_alert
    ;;
  stream)
    if (( INTERVAL_SEC < 1 )); then
      echo "Error: --interval must be >= 1." >&2
      exit 1
    fi
    i=0
    echo "Streaming telemetry every ${INTERVAL_SEC}s (count=${COUNT}, 0=infinite). Press Ctrl+C to stop."
    while (( COUNT == 0 || i < COUNT )); do
      send_demo_telemetry "$i"
      i=$((i + 1))
      if (( COUNT == 0 || i < COUNT )); then
        sleep "$INTERVAL_SEC"
      fi
    done
    ;;
esac

echo "Done."
