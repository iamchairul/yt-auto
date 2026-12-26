YT Auto - Prayer Schedule / Adhan patch

Copy these files over the matching files in the original project:

AndroidManifest.xml -> app/src/main/AndroidManifest.xml
CarScreens.kt -> app/src/main/java/dev/begati/youtubeauto/CarScreens.kt
PhoneActivities.kt -> app/src/main/java/dev/begati/youtubeauto/PhoneActivities.kt
YoutubeScreen.kt -> app/src/main/java/dev/begati/youtubeauto/YoutubeScreen.kt
PrayerTimes.kt -> app/src/main/java/dev/begati/youtubeauto/PrayerTimes.kt (new)
PrayerSettingsActivity.kt -> app/src/main/java/dev/begati/youtubeauto/PrayerSettingsActivity.kt (new)
PrayerScreen.kt -> app/src/main/java/dev/begati/youtubeauto/PrayerScreen.kt (new)
PrayerWidget.kt -> app/src/main/java/dev/begati/youtubeauto/PrayerWidget.kt (new)

Features:
- A small next-prayer chip on the Android Auto surface, top-right; tap it to open the prayer schedule.
- A native Jadwal Sholat item in YT Auto's Go to menu.
- Phone settings to save the current location, select a calculation method, choose an audio file, test the adhan, and enable scheduled playback.
- Offline calculation with selectable methods, defaulting to Kemenag RI (20/18 degrees).
- The next prayer alarm is rescheduled after it fires and after device boot/time/time-zone changes.
- Adhan audio is selected by the user from an audio file on the phone; no audio recording is bundled.

After copying:
1. Open YT Auto > Settings > Jadwal Sholat dan Adzan.
2. Enable location and tap Ambil lokasi GPS.
3. Select the calculation method.
4. Pick an adhan audio file and optionally tap Uji suara adzan.
5. Enable automatic adhan and save. Grant exact-alarm access if Android asks.
6. Rebuild and install the APK.

Notes:
- Coordinates are saved when you tap Ambil lokasi GPS. Repeat this when travelling to a new location.
- Prayer calculations are astronomical estimates; compare the times with your local official timetable and adjust your chosen method if needed.
- The app's prayer overlay is a compact informational chip. Validate it on your actual Android Auto head unit and follow local driving-safety rules.
- The source's Gradle wrapper could not download Gradle in this environment because network access to services.gradle.org was unavailable. XML validation and the standalone prayer-calculation Kotlin portion were checked, but a full Android build/device test was not completed.
