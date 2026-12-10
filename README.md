# 999 AUTO OBD · update channel

The 999 AUTO OBD Android app reads `update.json` here every time it opens and offers the new version inside the app.

- `update.json`: latest version number, what's new, download link and SHA-256 checksum
- `999_AUTO_OBD_<versionCode>.apk`: the signed app (Android only installs it over the existing app if it is signed with the same key)
