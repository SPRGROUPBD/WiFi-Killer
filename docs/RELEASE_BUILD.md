# Release-Ready Signed APK Build Instructions

## 1. Generate a Release Keystore (One-Time)
```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```
Keep `my-upload-key.jks` outside version control and store passwords securely.

## 2. Export Signing Environment Variables
```bash
export KEYSTORE_PATH="$(pwd)/my-upload-key.jks"
export STORE_PASSWORD="<your-keystore-password>"
export KEY_PASSWORD="<your-key-password>"
```

## 3. Build Signed Release APK & App Bundle
```bash
./gradlew :app:assembleRelease
./gradlew :app:bundleRelease
```

Outputs are generated at:
- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/bundle/release/app-release.aab`

## 4. Debug APK
For local LAN testing without a release keystore:
```bash
./gradlew :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`.

## 5. GitHub Actions Automated APK Build
This repository includes `.github/workflows/build-apk.yml`:
1. Push your code to GitHub (or run manually from **Actions → Build Android APK → Run workflow**).
2. Every push/PR automatically runs unit tests and uploads **`WiFi-Killer-debug-apk`** as a downloadable artifact.
3. For a **signed release APK** in GitHub Actions, add these three Repository Secrets under **Settings → Secrets and variables → Actions**:
   - `KEYSTORE_BASE64` — base64-encoded contents of `my-upload-key.jks` (`base64 -w0 my-upload-key.jks`)
   - `STORE_PASSWORD` — keystore password
   - `KEY_PASSWORD` — key password
   Then push a `v*` tag (e.g. `v1.0.0`) or run the workflow manually with `build_release: true` to download **`WiFi-Killer-release-apk`**.
