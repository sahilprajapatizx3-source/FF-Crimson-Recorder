# FF Crimson Recorder v2 (Zero-Heat Pro Edition + Cloud APK Builder)

A **Black & Red** Android gameplay recording app built with **Kotlin & Jetpack Compose**, engineered with an **Adaptive Thermal Engine** so your phone stays cool during long Free Fire rank pushes, plus a ready-to-run **GitHub Actions APK Builder**.

## What's New in v2
1. **Adaptive Zero-Heat Thermal Engine (`ThermalGuardManager.kt` + `GameplayRecorderService.kt`)**:
   - Uses Android `PowerManager` Thermal Headroom / Status APIs + Battery Temperature monitoring.
   - **Dynamic Bitrate & Resolution Scaling:** Automatically lowers bitrate (`10 Mbps -> 6 Mbps -> 4 Mbps`) or switches to `720p Cool Mode` before the phone overheats (`>= 40°C`).
   - **Frame Pacing & Hardware H.264/HEVC:** Prevents GPU/CPU spikes and frame drops.
2. **Pro Free Fire Features**:
   - **One-Tap Launch Free Fire + Record:** Starts recording and directly launches Free Fire / Free Fire MAX.
   - **Pause / Resume Recording (`Build.VERSION.SDK_INT >= N`):** Pause during lobby waiting time so videos stay compact and phone rests.
   - **Auto-Split Long Matches:** Automatically splits recordings at safe intervals/size thresholds so long ranked sessions never corrupt or fill RAM.
   - **Audio Mode Selector:** Choose **Mic Commentary**, **Game + Mic**, or **Silent (Zero Audio Overhead)**.
   - **In-Game Recordings Gallery & Quick Share:** View saved `.mp4` clips, check file sizes, and share directly to YouTube/WhatsApp/Instagram.
3. **Direct Online APK Build (No Android Studio Needed)**:
   - Includes `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, and `.github/workflows/build-apk.yml`.
   - Upload this folder to a GitHub repository -> Go to **Actions** tab -> Run workflow -> Download **`FF-Crimson-Recorder-v2-debug.apk`**.
