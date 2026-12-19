# KC Player

An open-source Android video, music, shorts, and media tools player built with **Kotlin**, **Jetpack Compose**, **LibVLC**, and **Material 3**.

> **Direct APK Release:** KC Player is distributed directly via GitHub Releases (not Google Play) to support full local storage access, direct streaming, and in-app updates.

---

## Features

- **Video Player:** Hardware/software decoding via LibVLC, gesture controls, smooth zoom/aspect ratio controls, adaptive quick settings & shortcuts bar, subtitle sync, chapters, Picture-in-Picture (PiP), and floating popup player.
- **Music Player:** Background playback, synced `.lrc` lyrics finder & editor, album art styles, Equalizer & Audio DSP, speed & sleep timer, queue management, and BeatBuddy 3D visualizer.
- **Shorts Player:** Fast vertical scrolling feed with instant pre-roll playback, WhatsApp status/clip support, Virtual Shorts for longer videos, liked filter, and adaptive description sheet.
- **Network Stream & Downloader:** Stream or download single videos, YouTube playlists, `.m3u` / `.m3u8` playlists, and multi-URL lists with thumbnails and multi-threaded downloads.
- **Media Tools:** MP4-to-Audio converter with embedded cover art & playlist/folder batch selection, Audio Splitter, Batch Rename, File Hash Checker, Cast/LAN Share, Private Vault, and Media Statistics dashboard.
- **In-App Updater:** Checks GitHub Releases automatically, verifies APK package & SHA-256 checksum, and installs updates directly.

---

## Download

Grab the latest signed APK from **[GitHub Releases](https://github.com/sujeetg563/KC-Player/releases/latest)**.

---

## Build Locally

**Prerequisites:** Android Studio (latest stable) and JDK 17.

1. Clone this repository:
   ```bash
   git clone https://github.com/sujeetg563/KC-Player.git
   ```
2. Open the project in **Android Studio** and let Gradle sync.
3. Optional: copy `.env.example` to `.env` if you want to customize environment properties (never commit `.env`).
4. Build and run the `debug` variant on your device or emulator.

---

## Automated Versioning & Releases

Releases are automated via **GitHub Actions** (`.github/workflows/android-release.yml`):

- **Manual release:** Go to **Actions → Build Release APK → Run workflow**, choose `patch`, `minor`, or `major` — GitHub automatically bumps `versionName` and `versionCode`, builds the signed APK, calculates SHA-256, updates `version.json`, and publishes a GitHub Release.
- **Tag release:** Push a tag like `v1.1.0` and the workflow builds and publishes it automatically with matching version metadata.

Pull requests automatically run compile checks and unit tests via `.github/workflows/android-ci.yml`.

---

## Contributing, Bugs & Support

Contributions, bug reports, and feature ideas are welcome!
- **Report a Bug / Request a Feature:** [GitHub Issues](https://github.com/sujeetg563/KC-Player/issues/new/choose)
- **Contact Developer:** [sujeetgautamspace@gmail.com](mailto:sujeetgautamspace@gmail.com)
- **Support Development:** [razorpay.me/@sujeetgautamspace](https://razorpay.me/@sujeetgautamspace)

Please read [CONTRIBUTING.md](CONTRIBUTING.md) and our [Code of Conduct](CODE_OF_CONDUCT.md) before opening a Pull Request.

---

## License & Credits

Licensed under the **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**.

Built with open-source libraries including:
- [LibVLC](https://www.videolan.org/vlc/libvlc.html)
- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor)
- [Jetpack Compose & AndroidX](https://developer.android.com/jetpack/compose)
- [Coil](https://coil-kt.github.io/coil/)
- [OkHttp](https://square.github.io/okhttp/)
