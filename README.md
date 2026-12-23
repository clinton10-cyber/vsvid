# VS Vid

Code Video Maker for Android. Paste HTML with a `<style>` block, pick typing speed and value tweaking, and it records a video of the code being typed in a VS Code style editor with a live preview. It keeps recording when you switch to other apps.

- Save writes the video to **Downloads/VSVid**.
- Every build is signed with the same key (`app/vsvid.keystore`), so each new APK installs over the last.
- Built on GitHub Actions (`.github/workflows/build-apk.yml`); the APK is in the run's artifacts and the `build-N` release.
