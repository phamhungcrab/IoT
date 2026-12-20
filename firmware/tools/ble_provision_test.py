#!/usr/bin/env python3
"""End-to-end BLE GATT + Backend X.509 provisioning test script (Phase 4).

Requirements:
    pip install bleak requests

Example:
    python firmware/tools/ble_provision_test.py ^
        --base-url https://api.taika.id.vn ^
        --username owner --password password123 ^
        --device-name "Node B An Ninh" ^
        --wifi-ssid "MyWiFi" --wifi-password "MyPassword" ^
        --target SmartHome-node-b
"""

import argparse
import asyncio
import json
import sys
from typing import Optional

import requests
from bleak import BleakClient, BleakScanner

SERVICE_UUID = "e7b50001-8c3a-4f1b-9a2d-504d48390000"
CHAR_DEVICE_INFO = "e7b50002-8c3a-4f1b-9a2d-504d48390000"
CHAR_CHALLENGE_NONCE = "e7b50003-8c3a-4f1b-9a2d-504d48390000"
CHAR_DEVICE_CERT = "e7b50004-8c3a-4f1b-9a2d-504d48390000"
CHAR_INTERMEDIATE_CERT = "e7b50005-8c3a-4f1b-9a2d-504d48390000"
CHAR_NONCE_SIGNATURE = "e7b50006-8c3a-4f1b-9a2d-504d48390000"
CHAR_PROVISION_CONFIG = "e7b50007-8c3a-4f1b-9a2d-504d48390000"
CHAR_PROVISION_STATUS = "e7b50008-8c3a-4f1b-9a2d-504d48390000"


async def read_chunked_cert(client: BleakClient, char_uuid: str, total_chunks: int) -> str:
    parts = []
    for idx in range(total_chunks):
        if idx > 0:
            await client.write_gatt_char(char_uuid, str(idx).encode("ascii"), response=True)
        raw = await client.read_gatt_char(char_uuid)
        parts.append(raw.decode("ascii"))
    return "".join(parts)


async def run_ble_provisioning(args: argparse.Namespace) -> None:
    base_url = args.base_url.rstrip("/")

    print(f"[1/7] Logging in to {base_url} ...")
    login_resp = requests.post(
        f"{base_url}/smarthome/api/v1/auth/login",
        json={"username_or_email": args.username, "password": args.password},
        timeout=15,
    )
    login_resp.raise_for_status()
    jwt = login_resp.json()["data"]["access_token"]
    headers = {"Authorization": f"Bearer {jwt}"}

    home_id = args.home_id
    if home_id is None:
        homes_resp = requests.get(f"{base_url}/smarthome/api/v1/homes", headers=headers, timeout=15)
        homes_resp.raise_for_status()
        page_data = homes_resp.json()["data"]
        homes = page_data.get("items") if isinstance(page_data, dict) else page_data
        if not homes and isinstance(page_data, dict):
            homes = page_data.get("content", [])
        if not homes:
            raise RuntimeError("No homes available for this user")
        home_id = homes[0]["id"]
    print(f"      Using home_id={home_id}")

    print(f"[2/7] Scanning BLE for '{args.target}' (service {SERVICE_UUID}) ...")
    discovered = await BleakScanner.discover(timeout=10.0, return_adv=True)
    exact_match = None
    service_candidates = []
    for dev, adv in discovered.values():
        adv_uuids = [u.lower() for u in (adv.service_uuids or [])]
        local_name = adv.local_name or dev.name
        if local_name == args.target:
            exact_match = dev
            break
        if SERVICE_UUID.lower() in adv_uuids:
            service_candidates.append((dev, local_name))

    device = exact_match
    if device is None and service_candidates:
        print(f"      Found {len(service_candidates)} SmartHome BLE candidate(s) without exact name; checking DEVICE_INFO...")
        expected_sn = args.target.removeprefix("SmartHome-") if args.target.startswith("SmartHome-") else None
        for cand_dev, cand_name in service_candidates:
            print(f"      Trying {cand_name or '<no-name>'} ({cand_dev.address}) ...")
            try:
                async with BleakClient(cand_dev, timeout=20.0) as probe:
                    probe_info = json.loads((await probe.read_gatt_char(CHAR_DEVICE_INFO)).decode("utf-8"))
                    if expected_sn is None or probe_info.get("sn") == expected_sn:
                        device = cand_dev
                        break
            except Exception as exc:
                print(f"      Probe failed ({type(exc).__name__}: {exc}); continuing...")
                continue
        if device is not None:
            await asyncio.sleep(0.5)

    if device is None:
        raise RuntimeError(
            f"ESP32 BLE device '{args.target}' not found "
            "(kiem tra mach da nap node-security & Serial Monitor co '[ble_prov] pairing mode active adv=SmartHome-node-b')"
        )
    print(f"      Found {device.name} ({device.address})")

    async with BleakClient(device, timeout=20.0) as client:
        info_raw = await client.read_gatt_char(CHAR_DEVICE_INFO)
        info = json.loads(info_raw.decode("utf-8"))
        print(f"[3/7] DEVICE_INFO = {info}")
        serial_number = info["sn"]
        if args.target and args.target.startswith("SmartHome-") and f"SmartHome-{serial_number}" != args.target:
            raise RuntimeError(f"Connected to wrong node '{serial_number}' (expected '{args.target}')")
        dev_chunks = int(info["dev_chunks"])
        inter_chunks = int(info["inter_chunks"])

        print("[4/7] Reading chunked X.509 certificates from ESP32 ...")
        device_cert_b64 = await read_chunked_cert(client, CHAR_DEVICE_CERT, dev_chunks)
        inter_cert_b64 = await read_chunked_cert(client, CHAR_INTERMEDIATE_CERT, inter_chunks)
        print(f"      device_cert_b64={len(device_cert_b64)} chars, inter_cert_b64={len(inter_cert_b64)} chars")

        print(f"[5/7] Requesting challenge nonce for serial='{serial_number}' ...")
        chal_resp = requests.post(
            f"{base_url}/smarthome/api/v1/homes/{home_id}/devices/provision-challenge",
            headers=headers,
            json={"serial_number": serial_number},
            timeout=15,
        )
        chal_resp.raise_for_status()
        nonce = chal_resp.json()["data"]["nonce"]
        print(f"      nonce={nonce}")

        sig_event = asyncio.Event()
        status_event = asyncio.Event()
        latest_sig: Optional[str] = None
        latest_status: str = ""

        def on_sig_notify(_sender, data: bytearray) -> None:
            nonlocal latest_sig
            val = data.decode("ascii", errors="replace").strip()
            if val:
                latest_sig = val
                sig_event.set()

        def on_status_notify(_sender, data: bytearray) -> None:
            nonlocal latest_status
            latest_status = data.decode("utf-8", errors="replace").strip()
            print(f"      [status notify] {latest_status}")
            status_event.set()

        await client.start_notify(CHAR_NONCE_SIGNATURE, on_sig_notify)
        await client.start_notify(CHAR_PROVISION_STATUS, on_status_notify)

        await client.write_gatt_char(CHAR_CHALLENGE_NONCE, nonce.encode("utf-8"), response=True)
        try:
            await asyncio.wait_for(sig_event.wait(), timeout=8.0)
        except asyncio.TimeoutError:
            latest_sig = (await client.read_gatt_char(CHAR_NONCE_SIGNATURE)).decode("ascii").strip()

        if not latest_sig:
            status_now = (await client.read_gatt_char(CHAR_PROVISION_STATUS)).decode("utf-8")
            raise RuntimeError(f"ESP32 failed to sign nonce (status={status_now})")
        print(f"      signature={latest_sig[:32]}... ({len(latest_sig)} chars)")

        print("[6/7] Calling Backend /register-x509 ...")
        reg_resp = requests.post(
            f"{base_url}/smarthome/api/v1/homes/{home_id}/devices/register-x509",
            headers=headers,
            json={
                "device_name": args.device_name,
                "room_id": args.room_id,
                "nonce": nonce,
                "device_cert": device_cert_b64,
                "intermediate_cert": inter_cert_b64,
                "signature": latest_sig,
            },
            timeout=20,
        )
        reg_resp.raise_for_status()
        creds = reg_resp.json()["data"]
        print(
            f"      Registered! tb_device_id={creds['tb_device_id']} "
            f"mqtt={creds['mqtt_host']}:{creds['mqtt_port']}"
        )

        print("[7/7] Writing PROVISION_CONFIG to ESP32 ...")
        cfg_payload = json.dumps(
            {
                "device_name": args.device_name,
                "wifi_ssid": args.wifi_ssid,
                "wifi_password": args.wifi_password,
                "mqtt_host": creds["mqtt_host"],
                "mqtt_port": args.mqtt_port_override or creds["mqtt_port"],
                "access_token": creds["access_token"],
            },
            separators=(",", ":"),
        ).encode("utf-8")

        status_event.clear()
        chunk_sz = 180
        for off in range(0, len(cfg_payload), chunk_sz):
            await client.write_gatt_char(
                CHAR_PROVISION_CONFIG, cfg_payload[off : off + chunk_sz], response=True
            )

        try:
            await asyncio.wait_for(status_event.wait(), timeout=5.0)
        except asyncio.TimeoutError:
            pass
        print("Done! ESP32 should now disable BLE, reboot, and connect to ThingsBoard.")


def main() -> int:
    parser = argparse.ArgumentParser(description="Test ESP32 BLE GATT X.509 Provisioning")
    parser.add_argument("--base-url", required=True, help="Backend base URL, e.g. http://localhost:8090")
    parser.add_argument("--username", default="owner")
    parser.add_argument("--password", default="password123")
    parser.add_argument("--home-id", type=int, default=None)
    parser.add_argument("--room-id", type=int, default=None)
    parser.add_argument("--target", default="SmartHome-node-a", help="BLE advertised device name")
    parser.add_argument("--device-name", required=True, help="Human-friendly device name")
    parser.add_argument("--wifi-ssid", required=True)
    parser.add_argument("--wifi-password", default="")
    parser.add_argument("--mqtt-port-override", type=int, default=None)
    args = parser.parse_args()

    try:
        asyncio.run(run_ble_provisioning(args))
        return 0
    except Exception as exc:
        print(f"FAILED: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
