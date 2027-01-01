# Changes

## 2.1.1

**Fixed**
- The live channels show their logos again. They had turned into plain names with 2.0.0.
- Typing a channel number on the remote works again in the player.

**Changed**
- TV-Plus is public. The app no longer needs a key of its own to find updates.

## 2.1.0

**New**
- TV-Plus updates itself. Once a day it looks for a new version, also while it is closed, and installs it when nobody is using it. Android 12 and newer need one permission for that, the first time. Older versions of Android ask on Home.
- The file for old and weak phones is called TV-Plus-phone-lite.

## 2.0.2

**Fixed**
- Channel 16 has its own logo in the style of the other channels, instead of an advertising picture.
- IPTV-ORG and Famelack have white logos on the same tile as everything else.

## 2.0.1

**Fixed**
- The live pictures on Home came to a stop when Home was rebuilt, for example after the notice at the first start or after a change in the favourites.

## 2.0.0

Built on original 2.0.00, which was rewritten from the ground up. The TV-Plus screens were moved over to it.

**New, from original 2.0.00**
- Films and series can be found on the web as well, without a Telegram sign-in. At the moment most of these sources refuse the app, as they do in original itself.
- Music page with search and suggestions.
- Famelack: television from all over the world.
- Connecting TorBox and Trakt accounts.

**New in TV-Plus**
- The programme guide is there from the first second. original 2.0.00 collects it over several minutes, and only while nobody is watching.
- The update check runs every hour instead of once a day, and the build survives small changes in a new original version.

**Fixed**
- A film whose source refuses it no longer leaves a black screen.
- The new pages of original use the TV-Plus colours, and the music page its own picture.

**Good to know**
- Android 7 or newer is needed (1.1.0 ran on older versions too).

## 1.1.0

First version under the name TV-Plus, built on original 1.0.76.

**New**
- Name, logo and banner.
- Update button beside the settings, on TV and phone.
- Films and series show their name, episode and end time in the player.
- Home loads by itself when the connection returns.

**Faster and lighter**
- The files are up to half the size: phone 48 MB instead of 98, TV 80 MB instead of 98.
- Pages of channels and shows open in about 0.6 seconds instead of 2. Lists are kept for ten minutes, and the ones you use most are fetched in advance on Wi-Fi.
- Films start sooner: one connection is used for all requests, and the first part is no longer loaded twice.
- Pictures take a fixed amount of memory and are released when the app is in the background.

**Fixed, in both versions**
- One channel that did not answer kept every list in the app waiting.
- Radio 90FM and 103FM closed the app.
- Editing or deleting one IPTV list removed others. Deleting now asks first.
- Episodes with the same name shared one "watched" mark, and losing the connection marked a film as watched.
- A film goes on by itself, from the same place, when the connection returns.
- BACK in the sign-in and "continue watching" windows left an empty page or closed Home.
- Messages in programmer's English are now clear sentences in Hebrew.
- 4:3 programmes were stretched.

**Fixed on the phone**
- Turning the screen off closed the player or lost the place.
- Radio went on after the app was swiped away.
- Choosing another episode while a film was in the small window played the old one or nothing.
- A fast swipe could count as a tap.

**Known limits**
- Some films and episodes no longer exist at their source, and Channel 13's archive has moved. The app says that they are not available.
- Films need a Telegram sign-in or another source, as in the original.
