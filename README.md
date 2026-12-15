# Tasbih

A tasbih counter and prayer times app for Android phones and Wear OS watches, with optional Zikr ring support.

Count on your watch's rotating bezel or a Zikr ring, and the count follows you across devices. Tasbih also works out prayer times for your location, reminds you before each prayer's time ends, and shows how long is left.

Built and tested on a Samsung phone running Android 17, a Galaxy Watch6 Classic and a Zikr ring. Other devices should work, but haven't been tested.

## Features

### Dhikr

- **33 / 33 / 34 sequence** (the default): Subhan Allah ×33, Alhamdulillah ×33 and Allahu Akbar ×34. It moves to the next dhikr by itself, and starts another round after 100.
- **Single dhikr:** Subhan Allah, Alhamdulillah, Allahu Akbar, La ilaha illa Allah, Astaghfirullah, Salawat, Subhan Allahi wa bihamdihi, Subhan Allahil Azim, La hawla wa la quwwata illa billah and Hasbunallahu wa nimal wakil.
- **Your own dhikr:** add up to eight.
- **Vibrate every** 10, 33, 99, 100 or 1000 counts, or at the end of each dhikr in the sequence.
- **All-time totals** that survive resets.

### Counting

| Device | How it counts |
|---|---|
| Zikr ring | Each press. The ring's number takes priority over everything else |
| Watch | Tap the screen, or turn the bezel or crown clockwise. Turning back does nothing |
| Phone | The app shows the count. The tap-to-count, counter strip and sequence widgets add one with each tap |

### Prayer times

- Calculated on the device for your current location, or for a city you search for.
- **School of thought:** Hanafi, Shafi'i, Maliki or Hanbali.
- **Calculation method:** Karachi, Muslim World League, ISNA, Egypt, Umm al-Qura or Dubai.
- Shows Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha and Tahajjud.
- Dhuhr is shown as Jummah on Fridays.
- Marks the times when prayer is forbidden: 20 minutes after sunrise and 20 minutes before Maghrib. The countdown card says when one is running.
- **Voluntary prayers** (optional, in Settings): Ishraq, Duha (Chasht) and Awwabin, with when each starts and ends, on the phone and watch.
- **Hijri date** that changes at Maghrib, with a ±2 day adjustment for local moon sighting.
- **Calendar** (phone, from the calendar button on the Prayer tab), from 1900 to 2150, with the expected Hijri date on every day:
  - **Day:** any date's times with when each prayer ends, picked from a date picker or stepped through day by day.
  - **Month:** a table of every day's times, with Hijri day numbers, a line where each Hijri month starts, and Fridays marked.
  - **Year:** the year split into stretches of consecutive days where every time stays within 2, 5 or 10 minutes, so a year reads as a few dozen cards rather than 365 rows. A ribbon above shows each day's daylight and twilight, with the stretches shaded; tap one to jump to it.

| | Hanafi | Shafi'i, Maliki, Hanbali |
|---|---|---|
| Asr starts when a shadow is | Twice an object's length | Once its length |
| Isha starts after the | White twilight (18°) | Red twilight (15°) |

Tahajjud starts at the last third of the night, measured from Maghrib to Fajr, for every school. Isha is treated as lasting until Fajr.

The voluntary prayers use these times, the same for every school:

| Prayer | Starts | Ends |
|---|---|---|
| Ishraq | When the forbidden time after sunrise ends | When Duha starts |
| Duha (Chasht) | A quarter of the way from sunrise to Maghrib | 10 minutes before Dhuhr, to stay clear of zawal |
| Awwabin | Maghrib | Isha |

> **Calculated times can differ from your local mosque by a few minutes.** The twilight angles are conventional approximations, so please check them against a local timetable.

### Alerts

- **Prayer time alerts** with a system sound or any audio file. Each prayer can be switched on or off.
- **"Have you prayed?" reminders** 10 to 60 minutes before a prayer's time ends.
- **Prayer time left:** an optional Live Update showing the time left and a route from start to end, with a **Mark as prayed** button. It returns at the next prayer.
- **Prayer alerts on watch:** the watch works out its own alerts, so they still arrive away from the phone. They only fire while the watch is being worn.

### Phone

- **Open on** the Tasbih or Prayer tab, chosen in Settings. Tapping a prayer alert still opens the prayer times.
- **Home screen widgets**, in Material You or the app's own colours, as chosen in Settings:
  - **Tap to count** (2×2): tap the ring to add one, with a bead tick. Tap the dhikr's name to open the counter.
  - **Today's prayers** (4×2): tap a circle to mark that prayer as prayed, or a name to see when its time ends.
  - **Countdown and Hijri date** (2×2): time left until the next prayer, and today's Hijri date in English and Arabic. Tap the date to open the calendar.
  - **Next prayer** (2×1): the next prayer, its time and how long until it starts.
  - **Counter strip** (4×1): the dhikr, its round and progress. Tap + to add one; tap reset twice to clear the count.
  - **Tasbih Fatimah sequence** (4×2): progress through the 33, 33, 34 sequence and today's total. Tap +1 to count, or a phrase to move to it.
  - **Whole day at a glance** (4×4): everything the Prayer tab shows for today, with circles to mark prayers.
  - **Forbidden-time alert** (4×1): counts down the forbidden time after sunrise and before Maghrib, and shows the next prayer the rest of the day.
  - **Month at a glance** (4×4): the month with its Hijri months and a dot for each prayer marked. Tap a day to open it in the calendar.
  - **Week streak** (4×1): the last seven days, each ring filling as that day's prayers are marked.
  - **Hijri date** (2×1): today's Hijri date, which moves on at Maghrib.
- **Live wallpapers**, set from Settings or the phone's wallpaper picker. The light follows your prayer times, from a starry Tahajjud through Fajr, midday, Maghrib and Isha:
  - **Masjid an-Nabawi:** the Green Dome and minaret, floodlit at night.
  - **Fairy Meadows:** Nanga Parbat above the pines, with huts that light up after dark. The picture is a drawn stand-in for now.
  - The sun follows its real path over your location, and shadows move to the other side as it crosses. The moon's phase follows the Hijri date.
  - **Live weather** (optional, in Settings): clouds, rain and dust from [Open-Meteo](https://open-meteo.com), checked at most once an hour with your location rounded to about 11 km. It's off by default, and the sky stays clear without it.

### Watch

- Bead ring that fills as you count.
- Complication for watch faces, in short, long and ranged styles.
- Tile showing the dhikr, count and progress.
- Buzzes at milestones while being worn, even when the count came from the ring.

### Zikr ring

- The ring's number sets the counters on every press, on connecting and every five minutes. For example, 70 gives Subhan Allah 33, Alhamdulillah 33 and Allahu Akbar 4.
- Holding the ring's button to reset it clears the sequence, keeping all-time totals.
- Buzzes at milestones, including counts made on the watch.
- Battery and charging state in Settings on the phone and watch.
- The ring shows its own prayer alerts, using your location and school.
- A foreground service keeps it connected with the app closed.

The ring's screen can't show custom text on the firmware tested, and its number can't be set from the phone.

## Install

Download both APKs from the same [release](../../releases/latest):

- `tasbih-phone-<version>.apk`
- `tasbih-watch-<version>.apk`

### Phone

Open the APK on your phone and allow installs from your browser or file manager when asked.

### Watch

Watches can't install an APK by tapping it, so use [adb](https://developer.android.com/tools/releases/platform-tools) over Wi-Fi:

1. On the watch, open **Settings > About watch > Software** and tap **Software version** seven times.
2. Open **Settings > Developer options** and turn on **Wireless debugging**. Make sure the watch is on the same Wi-Fi as your computer.
3. Tap **Pair new device** and run these with the details shown:

```sh
adb pair <watch-ip>:<pairing-port>
adb connect <watch-ip>:<debug-port>
adb -s <watch-ip>:<debug-port> install tasbih-watch-<version>.apk
```

Installing over a build signed with a different key fails. Uninstall that build first, which clears its saved counts.

### First run

1. Open Tasbih on the phone and allow location and notifications.
2. Open Tasbih on the watch.
3. To use a ring, go to **Settings > Zikr ring**, press the ring to wake it, and pick it from the list.
4. For reliable alerts, go to **Settings > Apps > Tasbih > Battery** on the phone and choose **Unrestricted**.

## Updates

Tasbih checks this repository's releases at most once a day when you open it, and you can tap **Check now** in Settings. Automatic checks can be turned off there. This is the app's only internet use, and GitHub sees your IP address when it happens.

- **Phone:** tap **Update phone** and confirm Android's prompt. The first time, you'll need to allow Tasbih to install apps.
- **Watch:** tap **Update watch**. The phone sends the update over the watch connection, which can take a few minutes. Then tap the notification on the watch and confirm.
- **Release notes:** when an update is found, Settings lists the notes of every release newer than yours, newest first. After the phone updates, a **What's new** sheet shows them once on the first launch. The notes are saved when the update is found, so the sheet needs no extra download. If they're missing, the phone fetches them once, unless automatic checks are off. The watch doesn't show notes, because they're on the phone.

Before installing, both devices check that the update is signed with the same key as the installed app, and Android enforces this too. Updates can't be silent, because Android requires your confirmation outside the Play Store. The updater can only update release builds, not debug ones.

## Build from source

You need Android Studio or JDK 21, and the Android SDK with platform 36.

```sh
./gradlew testDebugUnitTest assembleDebug
```

Debug builds are signed with your local debug key. Install both from the same computer, because **the phone and watch apps only sync when they share a signing key and package name.**

Debug builds also include an adb-only hook for exploring the ring's protocol. It isn't part of release builds.

### Project layout

| Module | Contents |
|---|---|
| `shared` | Counter state, sync, prayer times, settings and shared UI |
| `mobile` | Phone app, alerts and ring connection |
| `wear` | Watch app, watch alerts, complication and tile |

### How sync works

State moves between the phone and watch over the Wearable Data Layer, which queues it until they reconnect.

Each device keeps its own tally, and the total is their sum. A reset records what has been counted instead of erasing it, so merging is a per-device maximum and counts from both sides survive being offline. See `TasbihState`. Settings use the newest change. Prayer settings come from the phone, including whether voluntary prayers are shown. The tab the phone opens on stays on the phone, since the watch has no tabs.

The ring isn't merged like this. It's the source of truth, so `syncToRing` works out the counters directly from its number.

## Releases

Releases are built by the **Release** workflow, which runs only when started by hand:

1. Open **Actions > Release > Run workflow**.
2. Enter a version such as `0.2.0`, and optionally a summary.

It runs the tests, builds and signs both APKs, tags the commit and publishes the release.

### Changelog

Each release's notes are written automatically:

1. The optional summary you entered.
2. A list of every commit since the previous release, taken from their subject lines.
3. A link comparing the two versions.

So clear commit messages make a clear changelog. You can edit the notes on GitHub after publishing.

### Signing

The workflow needs these repository secrets:

| Secret | Value |
|---|---|
| `TASBIH_KEYSTORE_BASE64` | The release keystore, base64 encoded |
| `TASBIH_KEYSTORE_PASSWORD` | Its password |
| `TASBIH_KEY_ALIAS` | The key's alias |

**Keep a backup of the keystore.** Without it, future releases can't update installed copies.

## Known issues

- **Ring shutdowns:** the ring has sometimes switched off shortly after receiving its prayer setup. The cause isn't confirmed, so Tasbih only sends that setup when something changes. A shutdown also clears the ring's count, and so the counters.
- **Brief ring disconnects** can happen, and it reconnects by itself.
- **Switching dhikr with a ring:** the chosen dhikr takes the ring's number, which also adds to its all-time total.
- **Marking a prayer** applies to today's list, so last night's Isha can only be marked from the notification before dawn.
- **Samsung's Now Bar** draws Live Updates in its own way, so the notification may look different on other phones.

## License

Tasbih is source-available under the [PolyForm Noncommercial License 1.0.0](LICENSE).

You can read, use, change and share it for any non-commercial purpose, including personal use, study and use by charities and educational institutions. Commercial use isn't allowed. Because of that limit, this isn't open source in the formal sense.

Copyright 2026 Faraz Ahmad

## Credits

- Prayer times use [adhan-java](https://github.com/batoulapps/adhan-java) by Batoul Apps.
- [DM Sans](https://github.com/googlefonts/dm-fonts) and [Amiri](https://github.com/aliftype/amiri) are bundled under the SIL Open Font License. See [`licenses`](licenses).

This project isn't affiliated with or endorsed by any ring manufacturer, Samsung or Google.
