#!/usr/bin/env bash
set -euo pipefail

ACTION=""
SECRETS_ROOT=""
STATION_NAME="factory-g1"
SERIAL_NUMBER=""
MODEL_CODE="ENV_NODE_V1"
NONCE=""

usage() {
    cat <<'EOF'
Usage:
  ./pki.sh <Action> [options]
  ./pki.sh --action <Action> [options]

Actions:
  BootstrapDemo | IssueIntermediate | IssueDevice | SignNonce

Options:
  -a, --action <Action>          Action to execute (required)
  -r, --secrets-root <Path>      PKI secrets directory (default: backend/.pki-secrets)
  -t, --station-name <Name>      Intermediate CA station name (default: factory-g1)
  -s, --serial-number <Serial>   Device serial number
  -m, --model-code <Model>       Device model code (default: ENV_NODE_V1)
  -n, --nonce <HexNonce>         Hex nonce to sign
  -h, --help                     Show this help message
EOF
}

if [[ $# -gt 0 && "${1:-}" != -* ]]; then
    ACTION="$1"
    shift
fi

while [[ $# -gt 0 ]]; do
    case "$1" in
        -a|--action)
            ACTION="${2:-}"
            shift 2
            ;;
        -r|--secrets-root)
            SECRETS_ROOT="${2:-}"
            shift 2
            ;;
        -t|--station-name)
            STATION_NAME="${2:-}"
            shift 2
            ;;
        -s|--serial-number)
            SERIAL_NUMBER="${2:-}"
            shift 2
            ;;
        -m|--model-code)
            MODEL_CODE="${2:-}"
            shift 2
            ;;
        -n|--nonce)
            NONCE="${2:-}"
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

case "$ACTION" in
    BootstrapDemo|IssueIntermediate|IssueDevice|SignNonce)
        ;;
    "")
        echo "Error: Action is required." >&2
        usage >&2
        exit 1
        ;;
    *)
        echo "Error: Invalid action '$ACTION'. Expected one of: BootstrapDemo, IssueIntermediate, IssueDevice, SignNonce." >&2
        exit 1
        ;;
esac

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

if [[ -z "$SECRETS_ROOT" ]]; then
    SECRETS_ROOT="$BACKEND_DIR/.pki-secrets"
elif [[ "$SECRETS_ROOT" != /* ]]; then
    SECRETS_ROOT="$(pwd)/$SECRETS_ROOT"
fi

ROOT_DIR="$SECRETS_ROOT/root"
INTER_DIR="$SECRETS_ROOT/intermediate/$STATION_NAME"
DEVICES_ROOT="$SECRETS_ROOT/devices"

invoke_pki_cli() {
    local arg_line=""
    local arg
    for arg in "$@"; do
        if [[ "$arg" =~ [[:space:]] ]]; then
            arg="\"$arg\""
        fi
        if [[ -z "$arg_line" ]]; then
            arg_line="$arg"
        else
            arg_line="$arg_line $arg"
        fi
    done

    (
        cd "$BACKEND_DIR"
        ./gradlew :pki-cli:run --quiet --args="$arg_line"
    )
}

case "$ACTION" in
    BootstrapDemo)
        if [[ ! -f "$ROOT_DIR/root-ca.key.pem" ]]; then
            invoke_pki_cli "init-root-ca" "--out-dir" "$ROOT_DIR"
        else
            echo "Root CA already exists at $ROOT_DIR (skipping init-root-ca)"
        fi

        if [[ ! -f "$INTER_DIR/intermediate.key.pem" ]]; then
            invoke_pki_cli "issue-intermediate-ca" "--root-dir" "$ROOT_DIR" "--out-dir" "$INTER_DIR" "--name" "$STATION_NAME"
        else
            echo "Intermediate CA already exists at $INTER_DIR (skipping issue-intermediate-ca)"
        fi

        invoke_pki_cli "issue-device-cert" "--intermediate-dir" "$INTER_DIR" "--out-dir" "$DEVICES_ROOT/node-a" "--serial" "node-a" "--model" "ENV_NODE_V1"
        invoke_pki_cli "issue-device-cert" "--intermediate-dir" "$INTER_DIR" "--out-dir" "$DEVICES_ROOT/node-b" "--serial" "node-b" "--model" "SEC_NODE_V1"
        echo ""
        echo "BootstrapDemo completed. Trust Anchor PEM:"
        echo "  $ROOT_DIR/root-ca.cert.pem"
        ;;
    IssueIntermediate)
        invoke_pki_cli "issue-intermediate-ca" "--root-dir" "$ROOT_DIR" "--out-dir" "$INTER_DIR" "--name" "$STATION_NAME"
        ;;
    IssueDevice)
        if [[ -z "$SERIAL_NUMBER" ]]; then
            echo "Error: --serial-number is required for IssueDevice" >&2
            exit 1
        fi
        OUT_DIR="$DEVICES_ROOT/$SERIAL_NUMBER"
        invoke_pki_cli "issue-device-cert" "--intermediate-dir" "$INTER_DIR" "--out-dir" "$OUT_DIR" "--serial" "$SERIAL_NUMBER" "--model" "$MODEL_CODE"
        ;;
    SignNonce)
        if [[ -z "$SERIAL_NUMBER" || -z "$NONCE" ]]; then
            echo "Error: --serial-number and --nonce are required for SignNonce" >&2
            exit 1
        fi
        KEY_PATH="$DEVICES_ROOT/$SERIAL_NUMBER/device.key.pem"
        invoke_pki_cli "sign-nonce" "--key" "$KEY_PATH" "--nonce" "$NONCE"
        ;;
esac