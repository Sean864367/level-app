# Wall Level

Android app for Sean's Pixel: a camera level for marking level lines on
walls, plus a placement guide, an AR anchored line and stud map, a
magnetometer stud verifier, and guided job checklists.

v1.2 reorganized the surface around three big buttons — Level /
Find studs / Measure — with a plain-language verdict on the home
screen; see SPEC.md for the design decisions.

See [SPEC.md](SPEC.md) for the full design, the sensor/accuracy notes,
and the verification record.

Builds run in GitHub Actions (`.github/workflows/android-release.yml`,
manual dispatch): unit tests + signed release APK, published as a
prerelease asset. Signing uses a dedicated keystore held in repo
secrets (local copy in the gitignored `build-logs/ci-keystore/`).
