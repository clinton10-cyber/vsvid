# VS Vid

Code Video Maker for Android. Paste HTML with a `<style>` block, pick typing speed and value tweaking, and it records a video of the code being typed in a VS Code style editor with a live preview. It keeps recording when you switch to other apps.

- **Text size** (Large by default, or Medium and Small) sets how big the code is in the video. Large hides the file explorer to give the code more room, and the recording bitrate is higher so small text stays sharp.
- The video types the **whole HTML first**, then switches to the CSS tab and types the CSS.
- The editor **scrolls** to follow the cursor once the screen is full (it stays still until then).
- **Human mistakes** (Off / A few / Often): now and then it hits a wrong key, carries on for a couple of letters, notices, and backspaces. Sometimes a typo is left in, and a few lines later the editor **scrolls back up**, the pointer double-clicks the wrong word and the right one is typed in before it returns to where it was.
- Long lines (big inline SVGs, for example) are **pasted** instead of typed key by key, and the typing script no longer keeps a copy of the page for every keystroke, so long pages record without running out of memory.
- A **smart pointer** moves through the video like a real mouse: it hovers near the line being typed, glances at the preview, double-clicks the numbers being tweaked (the only text it highlights), clicks the style.css tab, and shows an I-beam over the code.
- When the typing ends and the finished page is taller than the preview, the **preview scrolls** down and back up before the video ends.
- Long lines **wrap** onto the next row, indented under the line they belong to, so nothing is cut off.
- Save writes the video to **Downloads/VSVid**. It needs no storage permission on Android 10 and newer. If Downloads cannot be written for any reason, the app shows the real reason and opens the system file picker so you can choose where to save.
- Every build is signed with the same key (`app/vsvid.keystore`), so each new APK installs over the last.
- Built on GitHub Actions (`.github/workflows/build-apk.yml`); the APK is in the run's artifacts and the `build-N` release.
- App icon: adaptive icon in `app/src/main/res` (background, foreground and a themed monochrome layer). Source SVG, 512/1024 PNGs and a preview sheet are in `branding/`.
