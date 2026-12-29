# yt-dlp droid
A lightweight, community-driven Android interface for [yt-dlp](https://github.com/yt-dlp/yt-dlp).

## Features
- Video downloads with resolution, frame rate and codec preferences
- MP3 extraction with selectable bitrate
- Background downloads with progress, speed and remaining time
- Download queue, history and storage overview
- In-app yt-dlp updates

## Requirements
Android 7.0 or newer on an ARM device (32-bit or 64-bit).

## Usage
1. Paste a link, or share it to the app from another app.
2. Choose video or MP3 and set the quality options.
3. Tap **Download**. Files are saved to `Download/ytdroid`.

If a supported site stops working, use **Update yt-dlp** and try again.

## Building
With JDK 17, Android SDK 36 and Gradle 8.11.1, run `gradle assembleDebug`.

## Contributing
The project is shaped by its community. Ideas, bug reports, documentation and code are all welcome.

- **Bug reports:** include the device model, Android version, site, selected options and error message. Remove private links and tokens.
- **Feature requests:** describe the problem and the proposed solution.
- **Pull requests:** discuss large changes in an issue first, keep each request focused and test on a device.
- **Decisions:** made openly in issues, with the reasoning recorded.

## Principles
- Lightweight and usable on low-end devices
- Clear interface, no ads, no tracking
- No DRM circumvention; download only content you have the right to
- Respectful collaboration

## License
Built on [youtubedl-android](https://github.com/yausername/youtubedl-android), licensed under GPL-3.0.
