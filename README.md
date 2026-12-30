# Turnus

An Android app that keeps track of things you want to do regularly: change the toothbrush, change
the bed sheets, descale the coffee machine. *Turnus* is German for a cycle that repeats.

You give each task an **interval**, for example every 2 months, and a **grace period**, for example
2 weeks. When a task is due, you see it in the list, but you still have time. Turnus only reminds you
when it gets serious: every day from the last day of the grace period, until the task is done.

<p>
  <img src="docs/tasks.png" width="19%" alt="List of tasks with colored bars">
  <img src="docs/details.png" width="19%" alt="History of a task">
  <img src="docs/statistics.png" width="19%" alt="Statistics with a trend">
  <img src="docs/badges.png" width="19%" alt="Badges in bronze, silver, gold and diamond">
  <img src="docs/widget.png" width="19%" alt="Widget on the home screen">
</p>

## Features

- **Tasks** sorted by due date, with a timeline and a traffic light: green (time left), orange
  (grace period), red (overdue)
- **Daily reminders** with buttons for "Done", "+3 days" and "+1 week"
- **Widget** with all tasks that can also tick them off
- **Statistics** that show whether you are getting more reliable
- **Badges** for meeting your deadlines, with a small celebration for each new one
- **History** of every task. Forgot to tick something off? Enter the right day later.
- **Undo** right after every change to your tasks, and a **log** of everything that happened
- **Export and import** as a file
- English and German, light and dark, Android 8.0 and newer

Everything stays on your phone. There is no account, no server, no advertising, and the app does not
even have the permission to use the internet. If you have turned on the Android backup, your data is
part of it.

## Good to know

- **Reminders are not exact to the minute.** They usually arrive within ten minutes, but Android may
  delay them for up to an hour while the phone is in deep sleep. More would need a special
  permission.
- **Some manufacturers stop apps in the background** to save battery. If reminders do not arrive,
  have a look at [dontkillmyapp.com](https://dontkillmyapp.com).

## How the statistics work

Every due date is a small test: was the task done on time, in the grace period, or too late? Your
**reliability** is the share of tests that were not too late.

- An overdue task counts as a miss right away, not only when it is finally done.
- Every completion remembers the interval of that time. Changing a task later does not change old
  results.

Whether you are **more reliable than before** is harder to answer than it seems. Simply comparing two
percentages is misleading: adding one easy task is enough to raise the overall number, although
nobody has improved. So Turnus compares the last six months with everything before, and each task
only with itself. Small differences are often just luck, so they are reported as "about the same".

### Badges

There are four kinds of badges, each in bronze, silver, gold and diamond:

| For | Bronze | Silver | Gold | Diamond |
| --- | --- | --- | --- | --- |
| Deadlines met in a row | 10 | 25 | 50 | 100 |
| Deadlines met in total | 25 | 100 | 250 | 500 |
| Days in a row without an overdue task | 7 | 30 | 90 | 365 |
| Percentage points more reliable than before | 5 | 10 | 20 | 30 |

Only deadlines count, not every tick. Otherwise many small tasks would be the easiest way to a badge.
The days without an overdue task are counted from your first tick on, because before that there was
nothing to do. Once earned, a badge stays, even if you delete the task later.

## Contributing

Everybody is welcome to help, also with small things such as a better text or a new language.

### Build the app

Open this folder in [Android Studio](https://developer.android.com/studio) and press *Run*. Or use
the command line, with Java 17 or newer and the Android SDK:

```
./gradlew assembleDebug   # builds app/build/outputs/apk/debug/app-debug.apk
./gradlew test            # runs the tests
```

The debug version can be installed next to the normal one. GitHub also builds it for every push, see
the tab *Actions*.

### Find your way around

The code is in `app/src/main/java/de/andreasgiemza/turnus`. If Kotlin or Android is new to you, start
with `data/Model.kt` and `ui/Components.kt`, their comments explain the basics.

| File | What it does |
| --- | --- |
| `data/Model.kt` | What a task is, when it is due and when it needs a reminder. Also the goals of the badges |
| `data/Store.kt` | Holds the data. Every change, undo, import and export goes through it |
| `data/Statistics.kt` | All calculations for the statistics |
| `reminder/Reminders.kt` | Alarms and notifications |
| `widget/TurnusWidget.kt` | The widget |
| `ActionReceiver.kt` | Reacts to alarms and to taps on notifications and the widget |
| `ui/App.kt` | Decides which screen is visible |
| `ui/...Screen.kt` | One file per screen |
| `ui/Charts.kt` | Timeline, curve and calendar |
| `ui/Badges.kt` | Medals and the celebration of new ones |

The way of the data is always the same: a tap calls a function of the `Store`. It saves the change
and publishes the new data. The screens, the reminders and the widget then update themselves.

### Add a language

1. Copy `app/src/main/res/values/strings.xml` to a new folder, for example `values-fr` for French.
2. Translate the texts.

That is all. Android picks the language of the phone. Since Android 13 you can also choose a
different one for Turnus in its settings.

### The data file

The app stores everything in one JSON file. An export has the same format:

```json
{
    "version": 1,
    "reminderTime": "18:00",
    "tasks": [
        {
            "id": 1,
            "name": "Change toothbrush",
            "interval": "3 MONTHS",
            "grace": "2 WEEKS",
            "createdOn": "2026-09-01",
            "completions": [
                { "date": "2026-09-01", "interval": "3 MONTHS", "grace": "2 WEEKS" },
                { "date": "2026-12-05", "interval": "3 MONTHS", "grace": "2 WEEKS" }
            ]
        }
    ],
    "log": [
        { "time": "2026-12-05T18:12:40", "action": "DONE", "taskName": "Change toothbrush", "date": "2026-12-05" }
    ],
    "badges": [
        { "kind": "CALM", "level": "BRONZE", "earnedOn": "2026-12-11" }
    ]
}
```

If you change this format, raise `AppData.CURRENT_VERSION` and convert older files in `Store.read()`.
That is not necessary for new values that have a default, such as `badges`.

### Publish a new version

Android only installs an update if it is signed with the same key as the version before. So keep the
key safe and never add it to this project. Tell Gradle where it is in the file
`.gradle/gradle.properties` in your home folder:

```
turnusKeystore=/path/to/turnus-release.jks
turnusKeystorePassword=...
```

Raise `versionCode` and `versionName` in `app/build.gradle.kts` and run `./gradlew assembleRelease`.
The result is `app/build/outputs/apk/release/app-release.apk`.

## License

Turnus is free software under the [GNU General Public License 3.0](LICENSE). You may use, share and
change it. If you publish a changed version, it has to be under the same license.

It uses [Jetpack Compose and other AndroidX libraries](https://developer.android.com/jetpack/androidx),
[Kotlin](https://kotlinlang.org) and [Material Symbols](https://fonts.google.com/icons), all under the
Apache License 2.0.

## Made with Claude

This app was made with [Claude](https://claude.ai), the AI assistant from Anthropic.
