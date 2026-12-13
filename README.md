# DriveDAB
DAB/DAB+ Digital Radio — Archimede Automotive

Development 0.1.0-dev. Standalone offline Android app, Java 17, minSdk 26, compile/target 35.
:radio pure Java contracts, engine, catalog and audio/session ports; :usb Android USB host and candidate driver; :app presentation and local persistence.
DTR-100/C100 identification is provisional: USB IDs alone do not identify a revision. No tuning/audio commands, decoding or live session until a verified hardware implementation. No production fixtures, Internet permission or automatic playback.
Official icon copied byte-for-byte from DriveHub. GT UI is a first implementation based on documented approved layout; visual comparison with the three reference PNGs and physical QS8 QA are still required.
Build with Gradle 8.9: gradle :radio:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug. CI only on development branch; no APK artifact upload or release.
