# Router Compatibility & Setup Guide

WiFi Killer controls **only wireless radio interfaces** (`wifi-device` / `wifi-iface` / `wireless`) and never disables WAN or reboots your router.

## 1. OpenWrt (Recommended)
- **Supported Versions**: OpenWrt 19.07 – 24.x with `uhttpd-mod-ubus` and `rpcd`.
- **Capabilities**:
  - Model & firmware detection via `system.board`
  - Individual 2.4 GHz, 5 GHz, and Guest Wi-Fi control via `uci` + `network.reload`
  - Real-time post-command state verification via `network.wireless.status`
  - Optional native `/etc/crontabs/root` scheduling if `rpcd` `file` ACL is granted
- **Router Setup**: Ensure `/ubus` is accessible on LAN (`http://<router-ip>/ubus` or HTTPS). Use a dedicated or root RPC user with `uci`, `network.wireless`, and `system` read/write ACLs.

## 2. MikroTik RouterOS (Recommended — Full Native Scheduling)
- **Supported Versions**: RouterOS v6.43+ and v7.x (`wireless` and `wifi`/`wifiwave2` packages).
- **Capabilities**:
  - Binary RouterOS API over TCP `8728` (or API-SSL `8729`)
  - 2.4 GHz, 5 GHz, and virtual/guest AP interface control
  - **Autonomous Native Scheduling**: Installs verified daily jobs in `/system/scheduler` (`wifikiller_<prayer>_off` / `_on`), allowing the router to execute Salah Wi-Fi pauses even when your phone is turned off or away from home.
- **Router Setup**: In WinBox/WebFig, go to **IP → Services** and enable `api` (port `8728`, restricted to your LAN subnet such as `192.168.88.0/24`).

## 3. Tenda (Model-Specific Local `/goform/` Support)
- **Supported**: Tenda models (e.g. F3, N301, AC6, AC8, AC10) exposing documented `/login/Auth` + `/goform/` wireless JSON endpoints on your local LAN (`192.168.0.1`).
- **Unsupported**: Newer app-only or encrypted Tenda firmware that does not expose `/goform/` wireless JSON endpoints.

## 4. TP-Link (Model-Specific Local Support)
- **Supported**: Legacy TP-Link routers exposing local `userRpm/WlanNetworkRpm.htm` HTTP Basic/cookie authentication (2.4 GHz radio toggle).
- **Unsupported**: Modern TP-Link Archer / Deco / Tether-cloud models using proprietary RSA/AES encrypted `stok` web sessions or cloud-only management. The in-app **Router Compatibility Checker** detects these models and clearly reports why they are unsupported rather than faking control.

## 5. Other Routers (D-Link, Netis, ASUS, Mercusys, Huawei, Xiaomi) / Custom Bridge
- Any local LAN HTTP bridge (on `192.168.x.x` / `10.x.x.x` / `.local`) or Home Assistant instance that accepts HTTP POST requests for Wi-Fi OFF and Wi-Fi ON endpoints.

## Execution Limitations
- If your router does **not** support native scheduling, your Android phone acts as the local LAN controller via `AlarmManager` + `WorkManager`. The phone must be powered on, connected to the home Wi-Fi network at prayer time, and exempted from aggressive battery-killing policies.
