# LightNature

A Light Phone III tool for naming what you find outdoors: **birds by their song**, recognised
on the phone itself, and **plants from a photo**, through Pl@ntNet. Everything you identify is
kept in one list, with where and when you found it.

## What it does

- **BIRDS**: press Listen, and the tool names every bird it hears until you press Stop. It runs
  [BirdNET](https://github.com/kahst/BirdNET-Analyzer) on the phone, so it works without a signal
  once the models are downloaded (about 25 MB, on first use). Tick the birds you want to keep.
- **PLANTS**: take a photo, or pick one from the album, and choose from Pl@ntNet's best matches.
- **FOUND**: everything you've kept, plants on the left and birds on the right. Each species has
  its own page with every time and place you found it.
- **Settings**:
  - **Use for**: *Birds and plants*, *Birds* or *Plants*. With one turned off, its button
    disappears and Found lists only the other. Nothing is deleted.
  - **Pl@ntNet key**: see below.
  - Photos in the list on or off, order A–Z or newest first, English or Norsk.

## Pl@ntNet key (plants only)

Plant identification uses [Pl@ntNet](https://plantnet.org)'s service, which needs a key. Each user
brings their own: it's free for personal use.

1. Create an account at [my.plantnet.org](https://my.plantnet.org) and copy your API key.
2. In the tool, open **FOUND → Settings (gear) → Pl@ntNet key** and enter it.

Birds need no key.

## Install

Download the APK from [Releases](../../releases) and install it with adb:

```sh
adb install LightNature-v1.0.3.apk
```

Later releases install over it and keep your finds.

The tool asks for the camera, microphone and location when it first needs them. Location is
optional: it records where you found something and helps the bird model rule out species that
don't live there.

### Photos in colour (optional)

LightOS shows everything in grayscale. LightOS's own Camera and Album switch that off while
they are open, and LightNature can do the same, but only after a one-time grant:

```sh
adb shell pm grant com.nature.lp3 android.permission.WRITE_SECURE_SETTINGS
```

Without it, the tool works the same and photos stay grey. Grayscale comes back as soon as you
leave the tool.

## Building

This repository is [Light's SDK](https://github.com/lightphone/light-sdk) (0.4.4) with the tool in
`tool/`. It differs from Light's SDK in three small ways, because the tool uses things Light's
SDK doesn't offer tools yet:

- `plugin/…/LocalDependencyAllowlist.kt`: allows LiteRT, which runs the bird model.
- `plugin/…/LightToolMetadata.kt`: allows the `WRITE_SECURE_SETTINGS` permission (colour photos).
- `sdk/ui/…/LightCameraCapture.kt` and `sdk/client/…/LightGrayscale.kt`: the camera screen and
  the grayscale switch.

```sh
./gradlew :tool:assembleRelease
```

Needs JDK 17 and the Android SDK. The APK is signed with the SDK's shared development key, so
builds from this repository can update each other.

## Credits and licences

- Code: MIT, like Light's SDK (see [LICENSE](LICENSE)).
- Bird model and species lists: [BirdNET](https://github.com/kahst/BirdNET-Analyzer) by the
  K. Lisa Yang Center for Conservation Bioacoustics (Cornell Lab of Ornithology) and Chemnitz
  University of Technology, licensed
  [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). The model is downloaded
  from [whoBIRD](https://github.com/woheller69/whoBIRD)'s model repository, and the way the tool
  uses it follows whoBIRD.
- Plant identification: [Pl@ntNet](https://plantnet.org).
- Bird photos: [Wikimedia Commons](https://commons.wikimedia.org), via Wikipedia.
- Norwegian plant names: [Artsdatabanken](https://artsdatabanken.no).
- Place names: [OpenStreetMap](https://www.openstreetmap.org/copyright) Nominatim.

Not affiliated with Light, BirdNET, Pl@ntNet or Wikimedia.
