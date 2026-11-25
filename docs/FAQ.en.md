# FAQ

**English** · [简体中文](FAQ.md)

## Many satellites visible, but zero used

Common causes:

- Ephemeris/time has not been decoded yet
- Only another constellation is selected in the filter
- The receiver is still cold-starting
- Simulated time is too far from receiver time

Check whether NMEA GGA/RMC contains a time, then inspect the `eph` flag.

## No satellites after clearing aiding data

Some phones stop scanning after aiding data is cleared. Reboot the phone and try again.

## 3D fix takes a long time

- Use airplane mode and disable network assistance
- Allow 2–5 minutes for a cold start
- Use a longer pre-roll for BeiDou B1I
- Keep RF attenuation stable

## Speed or heading is empty

At least one valid Location is required. The app prefers `Location.getSpeed()/getBearing()` and falls back to NMEA RMC.

## Time is not Beijing time

Change the display timezone in Settings; default is UTC-8. The navigation-message time is never rewritten.

## Show only GPS

On the Satellites tab tap **None**, then select GPS.

## No logcat output

Make sure capture is running:

```powershell
adb logcat -s GNSSCOPE GNSSCOPE_NMEA
```

If Android paused the app, reopen it and tap Start capture.
