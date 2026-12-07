# Mi Compartidor de Apps

**Free, open-source Android app to share your installed apps (APKs) with anyone
— by Bluetooth, Wi-Fi Direct, messaging apps or any share channel — with no
ads and no tracking.**

Pick any app installed on your phone and send its APK to another device in a
couple of taps, so the other person can install it even without internet or a
Play Store account. Built and maintained by Brailin Alvarez (Dominican
Republic) as a small personal tool, now public under the MIT license.

## Features

- Lists every installed app with its icon, name, package and size.
- Extracts and shares the APK of any installed app through the system share
  sheet (Bluetooth, Wi-Fi Direct, WhatsApp, Drive, etc.).
- No ads, no accounts, no tracking, no analytics.
- Tiny and dependency-free: plain Android SDK, no Gradle, no libraries.

## Build

Requires a JDK (17+) and the Android SDK command-line tools (platform
android-34, build-tools 34.0.0):

```sh
export JAVA_HOME=/path/to/jdk
export ANDROID_SDK=/path/to/sdk
./build.sh
```

This produces an **unsigned** APK (`MiCompartidorDeApps-unsigned.apk`). Sign
it with your own keystore if you want to distribute it.

## Layout

```
AndroidManifest.xml                 app manifest (com.brailin.compartirapps)
src/com/brailin/compartirapps/      MainActivity + ShareProvider (FileProvider)
res/layout/                         list and row layouts
res/mipmap-*/                       launcher icons
build.sh                            full build script (aapt2 + javac + d8)
```

## License

MIT — see [LICENSE](LICENSE). © Brailin Alvarez.

---

## En español

**Aplicación Android gratuita y de código abierto para compartir las
aplicaciones instaladas (APK) con quien sea** — por Bluetooth, Wi-Fi Direct,
WhatsApp o cualquier medio del menú de compartir — sin anuncios y sin rastreo.
Eliges una app de la lista y envías su APK a otro teléfono en dos toques, para
que la otra persona la instale aunque no tenga internet ni cuenta de Play
Store. Licencia MIT.
