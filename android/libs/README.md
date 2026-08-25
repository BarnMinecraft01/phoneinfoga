# Generated native archive

`phoneinfoga.aar` is produced from the Go sources in `mobile/` and is **not**
checked into the repository.

Build it from the repository root:

```sh
./scripts/build-android-aar.sh
```

The Gradle build fails with a pointer to that script if the archive is missing.
