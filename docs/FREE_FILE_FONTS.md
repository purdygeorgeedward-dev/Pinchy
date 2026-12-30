# Pinchy file browser fonts

Font files shipped in `app/src/main/res/font/` are unmodified static TTFs. Original family names and copyright/licence metadata are retained. Fonts are selectable only for filenames, metadata and gallery captions; they do not replace approved application branding. Bundled fonts are separately licensed under SIL Open Font License 1.1; full original notices ship in APK assets. System Sans/Serif/Monospace are provided by Android and are not redistributed by Pinchy.

| Family | Pinned upstream source | SHA-256 | Original notice in assets |
|---|---|---|---|
| Lato | [Google Fonts, d50d12f, Lato-Regular.ttf](https://github.com/google/fonts/blob/d50d12f162efc7bde4ce60f64b03949c56c9f317/ofl/lato/Lato-Regular.ttf) | `d636e4683231f931eda222d588e944d082bfd3bdba02f928bee461c0f185b251` | `font-licenses/Lato-OFL.txt` |
| Fira Sans | [Google Fonts, d50d12f, FiraSans-Regular.ttf](https://github.com/google/fonts/blob/d50d12f162efc7bde4ce60f64b03949c56c9f317/ofl/firasans/FiraSans-Regular.ttf) | `c29556a2719bf613ef3d5e070e40d903a8965d9c081beca1375dc1e6e0f93c23` | `font-licenses/FiraSans-OFL.txt` |
| Source Sans 3 | [Adobe source-sans, 6ff242b, SourceSans3-Regular.ttf](https://github.com/adobe-fonts/source-sans/blob/6ff242b93a9b863cbe55a27630e0d2d26bcc11de/TTF/SourceSans3-Regular.ttf) | `4644c81b86ec9caaa76b634889968ed3c4f4f52f054855933acc7c2b21e53b0f` | `font-licenses/SourceSans3-OFL.txt` |
| Nunito Rounded (existing default) | Existing Alpha 5 file `pinchy_rounded.ttf` unchanged | Existing app asset | `Nunito-OFL.txt` |

The new files are not subsetted, modified or relicensed. The Android font fallback remains available for glyphs outside the selected font's coverage.
