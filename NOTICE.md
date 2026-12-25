# Notices and Open Source Attribution

Hyro Music is free software under the GNU General Public License v3.0 (see `LICENSE`). It contains code from, and changes to, the projects below. Copyright notices in the source files stay with their authors.

## Echo Music, Metrolist and Vivi Music (GPL-3.0)
The Android app started from Echo Music, and contains code from Metrolist and Vivi Music:
- [Echo Music](https://github.com/EchoMusicApp/Echo-Music)
- [Metrolist](https://github.com/MetrolistGroup/Metrolist)
- [Vivi Music](https://github.com/vivizzz007/vivi-music)

## SimpMusic (GPL-3.0)
The desktop libmpv player binding and event loop implementation in `desktop/desktopApp/src/main/kotlin/hyro/music/desktop/player/mpv/` references patterns and designs from:
- **Project**: [SimpMusic](https://github.com/maxrave-dev/SimpMusic)
- **Author**: maxrave-dev
- **License**: GNU General Public License v3.0 (GPL-3.0)

## BitChord (GPL-3.0)
Keeping a music video's picture in time with the sound, and finding a song's video version, are adapted from or follow BitChord. The Listen Together protocol that the apps speak also follows BitChord's. The room server, a changed port of BitChord's backend that Hyro Music runs itself, isn't part of the apps and isn't in this repository:
- **Project**: [BitChord](https://github.com/TeamBitChord/BitChord) (`backend/`)
- **Authors**: Kushagra Singh (@kushagrasinghx) and BitChord contributors
- **License**: GNU General Public License v3.0 (GPL-3.0)

## Better Lyrics (GPL-3.0)
Synced lyrics are requested from the Better Lyrics service:
- **Project**: [Better Lyrics](https://github.com/better-lyrics/better-lyrics)
- **License**: GNU General Public License v3.0 (GPL-3.0)

## BravePipe and NewPipe Extractor (GPL-3.0)
The apps include NewPipe Extractor as a library. The Android app uses it as a second way to find a song's stream, in the engine named "BravePipe (NewPipe)":
- **Projects**: [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) and [BravePipe](https://github.com/bravepipeproject/BravePipe), which is based on NewPipe
- **License**: GNU General Public License v3.0 (GPL-3.0)
