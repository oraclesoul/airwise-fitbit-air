# Airwise

A simple, Google-style Android companion for the **Google Fitbit Air** band. It shows sleep, steps,
walking / running / cycling / swimming / strength workouts and vitals (heart rate, resting HR, HRV,
SpO₂, breathing rate, skin temperature, VO₂ max), and turns them into "going well / needs attention / tips" insights.

## How data gets in
The Fitbit Air has no screen and only talks Bluetooth to the Fitbit / Google Health app. Android apps cannot
read the band's Bluetooth stream directly, so Airwise reads what that app saves to **Health Connect**
(the official Android health data store) – nothing leaves your phone.

Automatic sync: when Bluetooth connects to your band, Airwise waits ~40 s (and again ~4 min) so the Fitbit
app can finish its sync, then reads Health Connect and shows a "Synced from your Fitbit Air" notification
if there is new data. A 15-minute background check is a fallback.

## Install on your phone
1. Copy `Airwise.apk` to the phone (or `adb install -r Airwise.apk`) and allow "install unknown apps".
2. Make sure Fitbit / Google Health is paired with the band and **sharing to Health Connect is turned on**.
3. Open Airwise → *Connect Health Connect* → *Allow all* (include background access) → allow Nearby devices + notifications.
4. Settings → pick your band under "Band to watch".

## Build
```
gradlew.bat :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk
```
Requires JDK 17 and Android SDK 36. Put your own `app/airwise-test.jks` next to `app/build.gradle.kts` to sign with it;
otherwise the release APK is signed with the debug key. (The key is git-ignored.)
The debug build also has a `SeedActivity` that fills Health Connect with fake data for testing.
