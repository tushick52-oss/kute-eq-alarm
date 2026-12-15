# Kute EQ Alarm

Modern Android alarm clock built with Kotlin + Jetpack Compose (Material 3).

Features:
- Multiple alarms with labels, tap to edit
- Repeat-day selection, vibration toggle, custom alarm sound picker
- Persistent storage (SharedPreferences + JSON)
- Snooze 5 / 10 min and dismiss from full-screen ringing UI
- Looping alarm sound in a foreground service, with vibration
- Exact-alarm scheduling, boot/time-change rescheduling, full-screen alarm notification

Build:
- GitHub Actions on push to main builds the debug APK, uploads artifact `debug-apk`, and publishes a release with `app-debug.apk`
- Local: install Gradle 8.3 + JDK 17, then `gradle assembleDebug`

Package: `com.example.kuteeq`
