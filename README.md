<div align="center">

<img src="assets/logo.webp" width="160" height="160" style="border-radius: 80px;"/>

# PixChive

### Native Android Gallery App

[![GitHub release](https://img.shields.io/github/v/release/DevSon1024/PixChive?label=Release&logo=github)](https://github.com/DevSon1024/PixChive/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/DevSon1024/PixChive/total.svg?logo=github)](https://github.com/DevSon1024/PixChive/releases)
[![License: MIT](https://img.shields.io/github/license/DevSon1024/PixChive)](LICENSE)
---
[![Platform](https://img.shields.io/badge/Platform-Android-00DE7A.svg?logo=android)](https://developer.android.com)
## Download

[![PixChive](https://img.shields.io/github/release/DevSon1024/PixChive.svg?maxAge=3600&label=Stable&labelColor=06599d&color=043b69)](https://github.com/DevSon1024/PixChive/releases)

## _Requires Android 8.0 or higher._

## Screenshots

<div align="center">
<img src="screenshots/HomeScreen.jpeg" width="30%" style="border-radius: 14px;"/>
<img src="screenshots/ChapterScreen.jpeg" width="30%" style="border-radius: 14px;"/>
<img src="screenshots/ChapterViewOptions.jpeg" width="30%" style="border-radius: 14px;"/>
<img src="screenshots/FavouriteScreen.jpeg" width="30%" style="border-radius: 14px;"/>
<img src="screenshots/ReaderScreenWithOptions.jpeg" width="30%" style="border-radius: 14px;"/>
<img src="screenshots/SettingsScreen.jpeg" width="30%" style="border-radius: 14px;"/>

</div>
</div>

---

PixChive is an Android image gallery and comic reader app that I'm building to make viewing large folders of images or manga chapters as seamless as possible.

My main focus is on creating a clean, fast experience that works completely offline with your locally stored images. If you read a lot of downloaded comics or manga chapter by chapter, or just want a lightweight and private way to browse a personal image archive, this app is designed for you.

## Features

- **Native Image Viewer:** Edge-to-edge full-screen viewer with gestures, ZoomImage pinch/double-tap, and gesture isolation against accidental page switches.
- **External Image Sessions:** Direct integration with Android system intents (`ACTION_VIEW`, `ACTION_SEND`, `ACTION_SEND_MULTIPLE`) from File Managers and social apps.
- **Parent Folder Discovery:** Automatically discovers neighbouring images in the same folder using MediaStore without altering your viewing position.
- **Thumbnail Strip:** Smooth horizontal filmstrip with 128px cached thumbnails and auto-centering for rapid browsing.
- **Image Metadata & Actions:** Detailed file dialog (dimensions, size, MIME type, path), Favorites, Share, Edit, and Scoped Storage deletion/recycle bin.
- **Ambient Background Blur:** Dynamic real-time blurred backdrop matching the current image colors.
- **Comic & Manga Reader:** Dedicated reading mode with Webtoon-style vertical scrolling and Right-To-Left (RTL) manga pagination.
- **Offline & Private:** Operates 100% locally with zero internet access, tracking, or telemetry.

## Native Image Viewer & External Integration

PixChive serves as a high-performance default image viewer for Android 8.0 through Android 16+:

- **Opening from External Apps:** Resolves `image/*` MIME types and `content://` / `file://` URIs delivered by file managers (Google Files, Samsung My Files), messaging apps (WhatsApp, Telegram), and cloud providers.
- **Multi-Image Selection:** When receiving multiple images via `ACTION_SEND_MULTIPLE`, images are displayed in the sender's exact order, deduplicated, without polluting the session with unrelated images.
- **Neighbouring Image Discovery:** For single-image launches, PixChive renders the target image instantly and asynchronously queries MediaStore to populate previous and next images from the same folder.
- **SingleTop & Process Death Restoration:** Preserves active page state across configuration changes (rotation, folding) and restores the exact image index after Android OS process death via `SavedStateHandle`.
- **Display-Bounded Performance:** Uses display-sized downsampling (`Precision.INEXACT`, `allowHardware = true`), adjacent bounded preloading (1 forward, 1 backward), and a 35% memory cache with `onTrimMemory` hooks to prevent memory pressure on 48MP+ camera captures.

## Supported Image Formats & Capabilities

| Format | Extension | Category | Support Status & Capabilities |
|---|---|---|---|
| **JPEG / JPG** | `.jpg`, `.jpeg` | Static | Full hardware-accelerated decode & EXIF orientation support |
| **PNG** | `.png` | Static | Full decode with dark-mode transparency checkerboard |
| **WebP** | `.webp` | Static & Animated | Lossless, lossy, and animated WebP decoding |
| **GIF** | `.gif` | Animated | Hardware-accelerated animated playback |
| **BMP / WBMP** | `.bmp`, `.wbmp` | Static | Full static bitmap decode |
| **ICO** | `.ico` | Static | App and web icon decode with transparency support |
| **HEIC / HEIF** | `.heic`, `.heif` | Platform-Dependent | Supported on Android 9.0+ (API 28+) via platform decoders |
| **AVIF** | `.avif` | Platform-Dependent | Supported on Android 12.0+ (API 31+) via platform decoders |
| **TIFF / TIF** | `.tif`, `.tiff` | Unsupported | Unsupported (provides "Open with Another App" action) |
| **JPEG XL** | `.jxl` | Unsupported | Unsupported (provides "Open with Another App" action) |
| **SVG** | `.svg` | Unsupported | Vector graphic format (handled via third-party viewer fallback) |

*Mismatched and extensionless files are automatically sniffed via magic byte inspection before falling back to system MIME types.*

## Permissions & Privacy Details

PixChive is designed with a privacy-first approach:

- **Zero Tracking:** No network requests, analytics, ads, or crash-reporting telemetry.
- **Scoped Storage Compliance:** Viewing external images operates strictly through transient URI grants (`Intent.FLAG_GRANT_READ_URI_PERMISSION`) without requiring any storage permissions.
- **Folder Discovery Permissions:** Scanning folder neighbours uses standard Android permissions: `READ_MEDIA_IMAGES` on Android 13+ (API 33+) or `READ_EXTERNAL_STORAGE` on Android 8–12. If not granted, the single opened image remains fully viewable.
- **No Broad Storage Requirement:** `MANAGE_EXTERNAL_STORAGE` is strictly optional for deep comic directory archive scanning and is **never required or prompted** for native image viewing.

## Tech Stack

The app is built natively for Android using Kotlin and Jetpack Compose. It follows an MVVM architecture and relies on Android's MediaStore and File APIs to handle local files efficiently.

_Note: The project is actively being developed and is part of a learning journey, so expect frequent updates and structural changes._

## Roadmap

Here are some of the things I'm currently working on or planning to add:

- Grid and list view toggling
- Better image caching and generating thumbnails
- Showing your reading progress within a chapter
- Automatically resuming your read from the last viewed page
- Bookmarking specific folders
- A fully immersive full-screen reading mode
- Refining the pinch-to-zoom interactions
- Adding more sorting options (by name, size, date)

## How to build and run

If you want to try it out or poke around the code:

1. Clone this repository:
   ```bash
   git clone https://github.com/DevSon1024/PixChive.git
   ```
2. Open the project in Android Studio.
3. Let Gradle sync the project files.
4. Run the app on your emulator or connected physical Android device.

## Contributing

If you're interested in helping improve PixChive, contributions are definitely welcome. Feel free to fork the repository, make your changes on a new branch, and open a pull request.

## License

This project is open-source and licensed under the GNU General Public License v3.0. You can check out the `LICENSE` file for more details.

## Author

Created by Devson.

You can find me on GitHub at [@DevSon1024](https://github.com/DevSon1024). If you find this project useful, I'd appreciate a star on the repo or any feedback you might have!
