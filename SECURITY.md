# Security Policy

## Supported versions

Security fixes go into the newest release of Hyro Music, for Android and Windows.

| Version | Supported |
|:--|:--|
| Newest release | Yes |
| Older releases | No, please update |

## Reporting a security problem

**Please don't open a public issue**, because others could use the problem before it is fixed.

Report it privately in one of these ways:

- **GitHub**: [report it privately here](https://github.com/BL4ZE-LEG1T/HyroMusic/security/advisories/new)
- **Instagram**: send a message to [@blaze._.4](https://www.instagram.com/blaze._.4) saying that you found a security problem in Hyro Music

It helps to include:

- What the problem is and what someone could do with it
- The Hyro version, and your Android or Windows version
- The steps to make it happen
- An idea for a fix, if you have one

Please never send your password, cookies or login details.

### What happens next

1. You get an answer once the report has been read.
2. The problem is checked and, if it is real, fixed in a new release.
3. After the fix is out, you are welcome to write about it. You can be named in the release notes if you like.

## Staying safe

- **Download Hyro only from** the [Releases page](https://github.com/BL4ZE-LEG1T/HyroMusic/releases) or [hyromusic.xyz](https://www.hyromusic.xyz/).
- **Keep Hyro up to date.** From version 1.1.0, it tells you about new versions.
- **Only scan a login code shown by Hyro on your own computer.** Scanning one from someone else would log their computer in to your account.
- **Lost a computer?** Open Linked devices in the Android app and log it out.

### Check that your APK is real

Every official Android release is signed with the same key. Its SHA-256 fingerprint is:

```
98bc6a4ac449da4c848118eab779d27ac0902d430b3289af56c05d7ba56ed515
```

From version 1.1.0, each release also has a `checksums.txt` with the SHA-256 of every file.

## How Hyro protects you

- **Login by QR code**: your login is encrypted on the phone, and only the computer that showed the code can open it. Each code works for two minutes.
- **Login on Windows**: it is saved encrypted for your Windows user.
- **Updates**: a downloaded update is checked against the release's checksum before it is installed.

## Android permissions

| Permission | Used for |
|:--|:--|
| Camera | Scanning the QR code to log in on a computer |
| Microphone | Recognising a song that is playing around you |
| Music and audio files | Playing the songs saved on your phone |
| Notifications | Playback controls and download progress |
| Bluetooth | Showing and using your headphones or speaker |
| Install apps | Installing an update of Hyro when you say so |

## Your data

- Hyro has no account system of its own. Logging in to YouTube Music is optional.
- Your settings, downloads and listening stats are kept on your device.
- The released Android app sends crash reports and usage statistics through Firebase, to find and fix problems.
- QR login, Linked devices and Listen Together use Firebase and Hyro's own server to connect your devices.
- Music, lyrics and song recognition come from other services, such as YouTube, which have their own privacy policies.

Thank you for helping to keep Hyro Music safe.
