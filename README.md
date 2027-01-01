<p align="center"><img src="art/cover.png" alt="TV-Plus" width="100%"></p>

<h3 align="center" dir="rtl">טלוויזיה ישראלית, סרטים, סדרות ורדיו באפליקציה אחת</h3>

<p align="center" dir="rtl">
<a href="https://github.com/Zlopii/TV-Plus/releases/latest/download/TV-Plus-tv.apk"><b>⬇ הורדה לטלוויזיה</b></a>
&nbsp;&nbsp;·&nbsp;&nbsp;
<a href="https://github.com/Zlopii/TV-Plus/releases/latest/download/TV-Plus-phone.apk"><b>⬇ הורדה לטלפון</b></a>
</p>

<p align="center"><img src="docs/img/tv-home.webp" alt="Home on a television: live channels with their pictures" width="100%"></p>

<div dir="rtl">

## התקנה בטלוויזיה

1. בטלוויזיה פותחים את חנות Google Play ומתקינים את האפליקציה **Downloader**.
2. פותחים את Downloader. אם הוא מבקש גישה לקבצים, מאשרים.
3. בשורת הכתובת מקלידים <code dir="ltr">github.com/Zlopii/TV-Plus</code> ולוחצים Go.
4. לוחצים על **הורדה לטלוויזיה** שבראש העמוד ומחכים שההורדה תסתיים.
5. לוחצים Install. אם הטלוויזיה חוסמת את ההתקנה, נכנסים להגדרות שהיא מציעה, מאשרים ל-Downloader להתקין אפליקציות וחוזרים אחורה.
6. פותחים את TV-Plus.

## התקנה בטלפון

פותחים את העמוד הזה בטלפון, לוחצים על **הורדה לטלפון** ופותחים את הקובץ שירד. אם הטלפון שואל, מאשרים לדפדפן להתקין אפליקציות.

הטלפון ישן או חלש, או שהקובץ לא נפתח? יש גם [גרסת Lite](https://github.com/Zlopii/TV-Plus/releases/latest/download/TV-Plus-phone-lite.apk).

## עדכונים

TV-Plus מחפשת גרסה חדשה פעם ביום. בפעם הראשונה שמופיע חלון עדכון, לוחצים **עדכון** ומאשרים ל-TV-Plus להתקין אפליקציות. באנדרואיד 12 ומעלה העדכונים הבאים מותקנים לבד. אפשר גם ללחוץ על **עדכון** בתחתית מסך הבית.

</div>

---

## In English

TV-Plus brings Israeli live TV, catch-up, films, series, radio and your own IPTV lists together in one app. There is one version for televisions, made for the remote, and one for phones, made for touch. The app itself is in Hebrew.

| Device | File | Needs |
|---|---|---|
| Android TV, Google TV, TV boxes | [TV-Plus-tv.apk](https://github.com/Zlopii/TV-Plus/releases/latest/download/TV-Plus-tv.apk) | Android 7 or newer |
| Phones and tablets | [TV-Plus-phone.apk](https://github.com/Zlopii/TV-Plus/releases/latest/download/TV-Plus-phone.apk) | Android 7 or newer, 64-bit |
| Old and weak phones | [TV-Plus-phone-lite.apk](https://github.com/Zlopii/TV-Plus/releases/latest/download/TV-Plus-phone-lite.apk) | Android 7 or newer, 32-bit |

Open the file on the device and allow the installation when Android asks. If a phone answers "App not installed", try the other phone file.

### What it does

- **Live TV with a timeline.** Jump back to a show that has already started or finished.
- **One player everywhere.** Skipping, subtitles, sound tracks, quality and "continue where you stopped" work the same in every section.
- **Made for the device.** On a television the arrows, OK and BACK are enough. On a phone there are gestures, full screen by turning it, and a small floating window.
- **Radio in the background**, with controls in the notification (phone).
- **Your own lists.** Add M3U addresses under IPTV.
- **Updates itself** once a day. See [how updates work](docs/UPDATES.md).

<p align="center">
<img src="docs/img/phone-home.webp" alt="Home on a phone" width="32%">
&nbsp;&nbsp;
<img src="docs/img/phone-live.webp" alt="A live channel on a phone, with the other channels below it" width="32%">
</p>

<p align="center">
<img src="docs/img/tv-vod.webp" alt="Catch-up on a television: the archives of the channels" width="49%">
<img src="docs/img/tv-player.webp" alt="The player on a television, with the timeline of the channel" width="49%">
</p>

### Building it yourself

This repository holds the TV-Plus screens, the players and the changes to the original app. The original app is not part of it.

```bash
./scripts/tools.sh        # fetches the build tools, once
./build.sh tv             # or: phone, phone-lite
```

The rest, including the signing key and where the original app goes, is in [docs/BUILDING.md](docs/BUILDING.md). What changed in each version is in the [changelog](CHANGELOG.md).

| Folder | Holds |
|---|---|
| `src/tv` | Screens and player for televisions, and everything both versions share |
| `src/phone` | Files that replace the television ones of the same name on phones |
| `scripts` | The steps that change the original app |
| `art`, `assets` | Logo, banner, fonts and channel logos |
| `docs` | Building and updating |

### Where it comes from

TV-Plus is an unofficial rework of the app original and is not connected to its maker. The code that finds and loads channels and programmes, and the list of servers it reads, are the work of original's maker. TV-Plus hosts no channels, films or programmes. Names and logos of channels and stations belong to their owners. Like original, it is meant for personal use.
