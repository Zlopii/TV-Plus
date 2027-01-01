<p align="center"><img src="art/cover.png" alt="TV-Plus" width="100%"></p>

<div dir="rtl">

## התקנה בטלוויזיה

### [⬇ הורדה לטלוויזיה](../../releases/latest/download/TV-Plus-tv.apk)

1. בטלוויזיה פותחים את חנות Google Play ומתקינים את האפליקציה **Downloader**.
2. פותחים את Downloader, ואם הוא מבקש גישה לקבצים, מאשרים.
3. בשורת הכתובת מקלידים <code dir="ltr">github.com/Zlopii/TV-Plus</code> ולוחצים Go.
4. לוחצים על **הורדה לטלוויזיה** שכאן למעלה ומחכים שההורדה תסתיים.
5. לוחצים Install. אם הטלוויזיה חוסמת, נכנסים להגדרות שהיא מציעה, מאשרים ל-Downloader להתקין אפליקציות, וחוזרים אחורה.
6. פותחים את TV-Plus.

בפעם הראשונה שמופיע חלון עדכון, לוחצים **עדכון** ומאשרים ל-TV-Plus להתקין אפליקציות. באנדרואיד 12 ומעלה העדכונים הבאים יותקנו לבד.

**בטלפון:** [הורדה לטלפון](../../releases/latest/download/TV-Plus-phone.apk). לטלפון ישן או חלש: [גרסת Lite](../../releases/latest/download/TV-Plus-phone-lite.apk).

</div>

---

Israeli live TV, catch-up, films, series, radio and your own IPTV lists in one app. There is one version for televisions, driven by the remote, and one for phones, driven by touch.

| | |
|---|---|
| ![Home on a phone](docs/img/phone-home.webp) | ![Home on a television](docs/img/tv-home.webp) |

## Download

Get the file for your device from the [latest release](../../releases/latest).

| Device | File | Needs |
|---|---|---|
| Android TV, Google TV, TV boxes | [`TV-Plus-tv.apk`](../../releases/latest/download/TV-Plus-tv.apk) | Android 7 or newer |
| Phones and tablets | [`TV-Plus-phone.apk`](../../releases/latest/download/TV-Plus-phone.apk) | Android 7 or newer, 64-bit |
| **Lite:** old and weak phones | [`TV-Plus-phone-lite.apk`](../../releases/latest/download/TV-Plus-phone-lite.apk) | Android 7 or newer, 32-bit |

Open the file on the device and allow installing from that source when Android asks. If the phone version answers "App not installed", take the other phone file.

## What it does

- **Live TV with a timeline.** Jump back to a show that has already started or finished by choosing it in the schedule.
- **One player everywhere.** Skipping, subtitles, sound tracks, quality and "continue where you stopped" work the same in every section.
- **Made for the device.** The TV version needs only the arrow keys, OK and BACK. The phone version has gestures, full screen by turning the phone, and a small floating window.
- **Radio in the background** with controls in the notification.
- **Your own lists.** Add M3U addresses under IPTV.
- **Updates itself** once a day, and has an update button beside the settings at the bottom of Home. See [how updates work](docs/UPDATES.md).

The interface is in Hebrew, right to left.

## Building

The repository holds the TV-Plus screens, players and patches. The original app they are applied to is not part of the source.

```bash
./scripts/tools.sh        # fetches the build tools once
./build.sh phone          # or: tv, phone-lite
```

Details, including the signing key and where the original file goes, are in [docs/BUILDING.md](docs/BUILDING.md).

| Folder | Holds |
|---|---|
| `src/tv` | Screens and player for the TV, and everything both versions share |
| `src/phone` | Files that replace the TV ones of the same name in the phone version |
| `scripts` | The steps that change the original, in the order `build.sh` runs them |
| `art`, `assets` | Logo, banner, fonts, channel signs |
| `docs` | Building, updating, structure |

## Origin

TV-Plus is an unofficial rework of the app original. The code that finds and loads the channels and programmes is the original maker's work, and so is the server list it reads. The original describes itself as private, for personal use and not for distribution, so this repository is meant to stay private too.
