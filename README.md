Problem : I had my phone password lost and it had this privacy feature, but my spare phone im using now doesn't have it so i build this app for my privacy.

# Root (wa-count)

Android app that replaces WhatsApp's message notifications with one green summary that shows
only the counts, everywhere (lock screen, home screen, inside other apps):

```
[WhatsApp icon]  WhatsApp
                 2 messages, 2 chats
```

- Tap it: WhatsApp opens and the count resets.
- Swipe it away: the count resets.
- Calls and ongoing WhatsApp notifications (WhatsApp Web, backups) are left alone.

## How it works

| Part | Language | Job |
|---|---|---|
| `rust/src/lib.rs` | Rust | Unread count per chat, the summary text, saving counts between restarts |
| `android/java/.../WaListener.java` | Java | Notification listener: passes each WhatsApp message notification to Rust, removes WhatsApp's own notification |
| `android/java/.../Summary.java` | Java | Posts the green summary notification (`android/res/layout/notif.xml`) |

Android only starts notification listeners that are Java/Kotlin classes, so the Java files are a
thin layer over the Rust library (`libwanotify.so`, called through JNI).

## Build

Needs the Android SDK (build-tools, `platforms/android-35`, an NDK), JDK 17 and Rust with the
Android target:

```bash
rustup target add aarch64-linux-android
ANDROID_HOME=/path/to/Android/Sdk ./build.sh        # -> build/wa-count.apk
(cd rust && cargo test)                              # Rust unit tests
```

On Windows, if linking fails with `LNK1104`, the path is too long: set `BUILD_DIR` to a short folder.

## Install

```bash
adb install -r build/wa-count.apk
adb shell pm grant com.pratham.wanotify android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener com.pratham.wanotify/com.pratham.wanotify.WaListener
```

Or open **Root** on the phone and tap **Notification access settings**.

Then in WhatsApp: **Settings → Notifications** → turn off **Use high priority notifications** for
Messages and Groups. Otherwise WhatsApp's own pop-up flashes for a moment before the app removes it.

## Limits

- WhatsApp's **Reply** and **Mark as read** buttons are gone, since its notification is removed.
- Reading a chat inside WhatsApp without tapping the summary does not lower the count; tapping or
  swiping the summary does.
