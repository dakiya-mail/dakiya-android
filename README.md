<div align="center">

<img src="docs/images/icon.png" width="84" alt="">

# Dakiya for Android

**All your mail, calendars and contacts, from a server that is yours.**

[Website](https://dakiya.email/) · [Install](#install-it) · [The server](https://github.com/dakiya-mail/dakiya) · [Limits](docs/limits.md) · [Build it](#build-it)

</div>

> [!IMPORTANT]
> **This is an AI project.** Dakiya's code, tests and documentation are written with AI, directed by a person. It is tested
> automatically and scanned for known security problems, but no independent security firm has audited it. It will hold
> your mail and your mail passwords, so look it over and decide for yourself before you rely on it.

The phone app for Dakiya, a mail client you run on your own server: mail from all your accounts, calendar
and contacts, with notifications, reading offline and several people signed in on one phone. It needs a Dakiya server
([dakiya](https://github.com/dakiya-mail/dakiya)) and Android 8 or later, and asks for your server's address when it starts.

It is in English, French, Hindi and Punjabi (translated by machine, not yet checked by speakers). What it does not do is in
[docs/limits.md](docs/limits.md); administration, passkeys and importing rules are in the web app only.

## Install it

Download the `.apk` of the newest [release](https://github.com/dakiya-mail/dakiya-android/releases) on the phone and open it;
Android asks once to allow installing from there. It is not in the Play Store and does not update itself: install a newer
release over it, and it keeps its sign-ins.

## Build it

With Java 17 and the Android SDK (platform 35):

    ./gradlew assembleRelease       # app/build/outputs/apk/release/app-release.apk
    ./gradlew testDebugUnitTest     # the tests

Without a key of yours the app is signed as a debug build, which is fine for trying it. To sign it, keep the key **outside**
this folder and name its settings in `local.properties` (which git leaves out):

    dakiya.signing=/path/to/keystore.properties

with `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in that file. Phones only take updates signed with the same
key, so keep it safe. For password managers to know your app and server are one, give the key's SHA-256 fingerprint to the
server as `ANDROID_APP_FINGERPRINTS`.

Notifications while the app is closed go through a Firebase project of the server's own, set up in its administration; the
app holds no keys of its own.

## Work on it

It is Kotlin with Jetpack Compose, all under `app/src/main/java/email/dakiya/android`.

- `ScreensTest` draws every screen, light and dark, without a phone. Run it before installing a build.
- Every text goes through `t("…")` or `tn(n, "one", "other")`, with its French, Hindi and Punjabi in
  `app/src/main/assets/i18n`.
- `api/Models.kt` holds the server's answers as the app reads them. Change it after the server's own types.
- Put the `dakiya` repository beside this one and the tests that compare the two run as well. A change that needs both is
  made on the server first.

[.github/CHECKS.md](.github/CHECKS.md) says what is checked on a pull request. Report security problems privately: on this
repository's page, **Security**, then **Report a vulnerability**.

## Licence

GNU Affero General Public License, version 3 or later, with a permission for Google's messaging libraries: see
[LICENSE](LICENSE) and [NOTICE](NOTICE).
