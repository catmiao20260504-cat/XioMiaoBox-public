# xio-miao box

Native Android toolbox in Kotlin and Jetpack Compose with a liquid glass UI. Package `com.xiomiao.box`, minSdk 33, targetSdk 35.

Tools: terminal (proot + Alpine), GPS (map, track recorder, mock location, route playback), images (compress, convert, GIF, EXIF).

## Build

No Gradle wrapper is included.

```
python3 scripts/fetch-proot.py
gradle :app:assembleDebug
```

APKs are not signed with a project key. Set `XIO_KEYSTORE_PATH`, `XIO_KEYSTORE_PASSWORD`, `XIO_KEY_ALIAS` and `XIO_KEY_PASSWORD` to sign with your own.

## License

MIT, see `LICENSE`. Third-party components are listed in `docs/THIRD_PARTY.md`.
