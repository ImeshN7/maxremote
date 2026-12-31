# Max Remote

An unofficial Android phone app for controlling a TV that runs
**MAXHUB ScreenShare receiver RC.3.13.2810.195** (package
`com.maxhub.screenshare.server.tv`).

I made it because the original phone app is too old and crashes on my phone
as soon as it opens. The TV side is untouched: the original receiver app stays
on the TV, and this app talks to it instead of the original phone app.

## How it was made
- I reverse engineered the original MAXHUB / CVTE phone apps and the TV
  receiver app to see how they talk to each other.
- The TV receiver code is protected by a packer. I did not break that, so
  everything here comes from the phone apps and from watching what the
  receiver answers.
- Control uses the manufacturer's own CRCP protocol. The native library that
  speaks it, `libcrcp_bundle.so`, is taken from the original phone app, and the
  Java classes around it keep the original names because the library looks them
  up by name.
- Some features use plain HTTP calls the TV answers on ports 7433 and 7434
  (status, app list, open and uninstall app, text upload).

## Features
| Tab | What it does |
| --- | --- |
| Remote | Direction pad, Home, Back, Menu, volume, power (hold) |
| Mouse | Slide to move, tap to click, strip on the right to scroll |
| Screen | Mirror the phone, show the camera on the TV, see and touch the TV screen |
| Media | Send photos, video or music from the phone |
| Apps | List the TV's apps, tap to open, hold to uninstall |
| Text | Send typed or pasted text and links, no length limit |

You can also use **Share** in another app and pick Max Remote.
Mirroring sends picture only, no sound.

## Use
1. Put the phone and TV on the same Wi-Fi and open the receiver app on the TV.
2. Enter the TV IP address (or its connect code) and tap **Connect**.
   The app reconnects to the last TV when it starts.

## Build
Android project, plain Java, no AndroidX. Open **Actions > Build APK** after a
push and download the `max-remote-apk` artifact, or run `gradle assembleDebug`
with JDK 17 and the Android SDK.

## Status
I tested this myself on one TV for about a month. It is not guaranteed to work
on other TV models or receiver versions. **There will be no future updates.**
Use it at your own risk.

## Legal
This is an unofficial project, not affiliated with or endorsed by MAXHUB or
CVTE. The native libraries in `app/src/main/jniLibs` belong to CVTE; they are
not covered by any licence of mine and are included for interoperability only.
