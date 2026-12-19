# KC Player

[![Platform](https://img.shields.io/badge/platform-Android%20(Kotlin)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

<p>
  <a href="https://github.com/sujeetg563/KC-Player/releases/latest">
    <img src="https://img.shields.io/badge/Direct%20Download-KC--Player.apk-2EA44F?style=for-the-badge&logo=android&logoColor=white" alt="Direct Download KC Player APK">
  </a>
  <a href="https://razorpay.me/@sujeetgautamspace">
    <img src="https://img.shields.io/badge/Support-UPI%20%2F%20Razorpay-072654?style=for-the-badge&logo=razorpay&logoColor=white" alt="Support via Razorpay">
  </a>
</p>

An open-source Android video, music, shorts, and media tools player built with **Kotlin**, **Jetpack Compose**, **LibVLC**, and **Material 3**.

> **Direct APK Release:** Distributed directly via GitHub Releases (not Google Play) for full local storage access, direct streaming, and in-app updates.

---

## Security & Checksum Verification

- **SHA-256 Checksum:** Verify the published hash on the Releases page before installing `KC-Player.apk`:
  ```text
  REPLACE_WITH_LATEST_RELEASE_SHA256
  ```
- **In-App Updater:** Checks `version.json`, verifies the APK package and SHA-256 checksum, and launches the installer.

---

## Download & Install

1. Download the latest `KC-Player.apk` using the **Direct Download** button above or from [GitHub Releases](https://github.com/sujeetg563/KC-Player/releases/latest).
2. Open the file and allow **Install unknown apps** for your browser or file manager when prompted.
3. Launch KC Player and grant media permissions.

---

## Features

- **Video Player:** LibVLC (HW + SW decoding), gestures, zoom/aspect ratio controls, PiP, floating popup, subtitle sync, and chapters.
- **Music Player:** Background playback, synced `.lrc` lyrics, Equalizer/DSP, and BeatBuddy 3D visualizer.
- **Shorts (QShot):** Vertical feed, pre-roll playback, and WhatsApp status/clip support.
- **Network Stream & Downloader:** Single videos, YouTube playlists, `.m3u`/`.m3u8`, and multi-threaded downloads.
- **Media Tools & Privacy:** MP4-to-Audio, Audio Splitter, Batch Rename, Hash Checker, Status Saver, Wi-Fi QR Share, and Private Vault.

---

## Permissions

| Permission | Why It's Needed |
| :--- | :--- |
| Media / Storage | Scan and play local videos and music |
| Notifications (Android 13+) | Playback and download progress |
| Install Unknown Apps | Install GitHub Releases APK updates |
| Folder Access (SAF) | Read the WhatsApp statuses folder (one-time) |
| Wi-Fi / Camera | QR share and scan (when used) |
| Internet | Streams, downloads, artwork, and update checks |

---

## Support & Contact

- **UPI / Razorpay:** [razorpay.me/@sujeetgautamspace](https://razorpay.me/@sujeetgautamspace) | UPI: `8303660710@upi`
- **Email:** [sujeetgautamspace@gmail.com](mailto:sujeetgautamspace@gmail.com)
- **Issues:** [GitHub Issues](https://github.com/sujeetg563/KC-Player/issues/new/choose)

---

## License

Licensed under **GPL-3.0** — see [LICENSE](LICENSE).
