# BoltWeather

A plain weather app for Android: current conditions, hourly, 10 days, radar and alerts.
No ads, no account, no tracking, no Google libraries.

## Features

- **Locations** — use the phone's GPS or add places by city name or ZIP code. Switch from the
  name at the top of the screen.
- **Now** — temperature, feels like, wind and gusts, humidity, dew point, pressure, visibility,
  UV index, cloud cover, sunrise and sunset, plus the next 24 hours.
- **Hourly** — the next 48 hours.
- **10 Day** — highs, lows and chance of precipitation; tap a day for details.
- **Radar** — pan and zoom map with an animated loop of the last 50 minutes (US only).
- **Alerts** — every active National Weather Service alert for the location (US only).
  Notifications are opt-in and only sent for the alert types you tick in Settings; Tornado
  Warning is the only one ticked to start with.

- **Widget** — a 2 × 2 home screen widget with the current conditions, temperature, feels like,
  and the high and low for today, for the location selected in the app. Tap it to open the app.
  It refreshes about every 30 minutes.

## Things to know

- Alerts are checked about every 15 minutes, the shortest interval Android allows a background
  task. A warning can therefore reach you up to 15 minutes late. Keep the phone's built-in
  emergency alerts turned on.
- Background checks cover your saved locations and the last GPS position seen while the app was
  open. The app does not ask for background location.
- On GrapheneOS, allow the Network permission for the app.

## What leaves the phone

Nothing that identifies you. Requests carry only what is needed to answer them:

| Service | Receives |
| --- | --- |
| [Open-Meteo](https://open-meteo.com) | coordinates rounded to about 100 m (forecast); search text (place search) |
| [US National Weather Service](https://www.weather.gov) | the same rounded coordinates (alerts, town name) |
| [NOAA](https://www.noaa.gov) radar service | which area of the radar map you look at |
| [OpenStreetMap](https://www.openstreetmap.org/copyright) | which map tiles you look at |

Each service also sees your IP address, as with any internet request.

## Install

Download `BoltWeather.apk` from the [latest release](../../releases/latest), or add this
repository to [Obtainium](https://obtainium.imranr.dev) to get updates.

## Build

```
./build.sh          # debug APK in out/
./build.sh release  # signed release APK; needs the release key (see build.sh)
```

Needs JDK 17 and the Android SDK (`local.properties` with `sdk.dir`).

## Credits and license

Weather data by Open-Meteo.com (CC BY 4.0); in the US the forecast is NOAA's National Blend of
Models, the same guidance the official NWS forecast is built on. Alerts from the National Weather
Service, radar from NOAA's quality-controlled MRMS mosaic. Map data © OpenStreetMap contributors.

MIT, see [LICENSE](LICENSE).
