# Triber Dashboard – Phase 1+2 (read-only OBD-II over ELM327 Bluetooth Classic)

## Get the APK (no Android Studio needed)
1. Create a GitHub repo, push this folder to it.
2. Open the repo's **Actions** tab -> "Build APK" -> run finishes -> download artifact `triber-dashboard-debug-apk`.
3. Unzip, copy `app-debug.apk` to the phone, install (allow unknown sources).

## Or with Android Studio
Open this folder, let it sync, Run on a phone (USB debugging). Android Studio creates the Gradle wrapper.

## First test in the car
1. Plug in ELM327, ignition ON (engine running is best). Pair it in Android Bluetooth settings (PIN usually 1234 or 0000).
2. Open app -> allow Bluetooth permission -> tap the adapter.
3. The "Raw log" shows every init command and reply. If anything fails, send me that log.

Read-only: only mode 01 requests plus ATRV/ATDP are sent. No DTC clearing, no writes.
