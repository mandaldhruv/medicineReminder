# Medicine Reminder

Medicine Reminder is an offline Android app for setting up and hearing family medicine reminders. It supports Android 8.0 and later and keeps schedules and imported sounds on the phone.

## Install

1. Download [MedicineReminder.apk](outputs/MedicineReminder.apk) to the Android phone and open it. Android may ask you to allow app installs from the browser or file manager you used.
2. Open **Medicine Reminder**. Go to **Settings** and allow **Exact alarms** and **Notifications**. Make sure the phone’s alarm volume is audible.
3. Tap **Add Medicine**, enter a name, choose the schedule and times, and save. Use **Stop sound** on an alarm notification or **Stop all alarm sounds** in the app.

The APK is debug-signed for direct installation. To build an update that preserves existing installations, keep using the signing key that signed the installed APK.

## Reminders

- The Today screen shows the next scheduled time and a countdown in days, hours, and minutes. It lists today’s reminders in time order.
- Use Medicines to edit, pause, resume, or delete any medicine. Each medicine can have multiple times, a start date, an optional inclusive end date, optional dose or instructions, and its own alarm sound.
- In the medicine editor, turn on **Follow-up alarm**, choose a delay from 0–59 minutes, and pick its own sound. Each main alarm starts a separate follow-up for that dose. Use the red **Stop alarm** button to silence the main alarm. **Yes** and **No** become available two minutes after the main reminder while its follow-up is pending. **Yes** cancels that dose's follow-up. **No** or no answer keeps the chosen alarm time, including delays of 0–2 minutes.
- A pending follow-up appears in **Next Reminder** when it comes first. It survives closing the app and a restart. Editing, pausing, or deleting a medicine clears its pending follow-ups.
- Choose daily, selected weekdays, or every N days. Interval schedules count local calendar days from the start date. The editor previews upcoming interval dates. A missed or dismissed alarm leaves the schedule anchored to the start date.
- Preview a phone alarm, the included tone, or an audio file. The app copies imported sounds into its private storage so they remain available after restarting the phone. The audio file picker accepts playable files up to 50 MB.
- When more than one medicine is due, the app posts a notification for each and cycles through their sounds. Sound stops automatically after two minutes if left ringing.
- Android controls lock-screen notification visibility and alarm volume. Allow exact alarms and notifications for reminders to ring and show the stop controls. After using Android’s **Force stop** command, open Medicine Reminder again to restore alarms.
- Follow the phone’s appearance setting or choose Light or Dark. Both use the same mint and forest-green frosted design, with a floating navigation bar for Today, Medicines, and Settings. Poppins is bundled under the [SIL Open Font License](app/src/main/assets/fonts/OFL.txt).

## Build and test

The Android project has no runtime dependencies or network permission. Open the repository in Android Studio using JDK 17 and Android SDK Platform 35, or build it on Windows with a JDK and Android Build Tools 35.0.1.

```powershell
./build-apk.ps1 -SdkPath 'C:\path\to\Android\Sdk'
./test-schedules.ps1
```

The standalone build script writes and verifies `outputs/MedicineReminder.apk`. Its local signing key lives in `.signing`. The schedule tests cover daily and selected-weekday reminders, the Sunday-to-Monday alternate-day example across New Year, multiple times, simultaneous medicines, edit/pause/resume/delete calculations, and daylight-saving and time-zone changes.
