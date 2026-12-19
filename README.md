# ClashPoint Nexus for Android

The phone version of [ClashPoint Nexus](https://github.com/Eoinknd16/ClashPointNexus): a customisable home screen, a media player, and a remote for a PC running Nexus.

## What it does

- **Launcher:** a home screen you lay out yourself, with blocks, widgets, folders and a searchable app drawer
- **Movies & TV:** browse and play through community addons, with subtitles, continue watching and a library
- **PC link:** remote control, wake-on-LAN, and send what you're watching to the PC
- **Markets:** stock signals, portfolio and alerts, using a [NexusMarkets](https://github.com/Eoinknd16/NexusMarkets) server
- **Themes:** shared with every other version of Nexus

## Install

Download the APK from [Releases](../../releases). Updates are then offered inside the app, on a Stable or Beta channel.

## Pair with a PC

1. On the PC, open **Settings > Phone Link > Show Pairing Code**.
2. On the phone, open **Settings > Living room PC** and enter the address and code shown.

## Building

Open the project in Android Studio, or run `./gradlew assembleDebug`. GitHub Actions builds every push, and pushes to `main` are released as a beta.

Releases are signed with keys held as GitHub secrets, and the app checks each update's signature before installing it.
