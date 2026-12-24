# VS Vid

Code Video Maker for Android. Paste HTML with a `<style>` block, pick typing speed and value tweaking, and it records a video of the code being typed in a VS Code style editor with a live preview. It keeps recording when you switch to other apps.

- **Text size** (Large by default, or Medium and Small) sets how big the code is in the video. Large hides the file explorer to give the code more room, and the recording bitrate is higher so small text stays sharp.
- The video types the **whole HTML first**, then switches to the CSS tab and types the CSS.
- The editor **scrolls** to follow the cursor once the screen is full (it stays still until then).
- **Human mistakes** (Off / A few / Often): now and then it hits a wrong key, carries on for a couple of letters, notices, and backspaces. Sometimes a typo is left in, and a few lines later the editor **scrolls back up**, the pointer double-clicks the wrong word and the right one is typed in before it returns to where it was.
- Long lines (big inline SVGs, for example) are **pasted** instead of typed key by key, and the typing script no longer keeps a copy of the page for every keystroke, so long pages record without running out of memory.
- **Fonts, icons and images**: Google Fonts and other `<link>` / `@import` stylesheets, icon fonts such as Font Awesome, and `<img>`, `srcset` and CSS `url(...)` images are downloaded and shown in the preview (the app now has the Internet permission and fetches natively, so websites' CORS rules do not get in the way). You can also pick your own font, icon and image files; they are used wherever the code mentions the same file name, and a font file works by its name. Large photos are shrunk and only the Latin woff2 font file is kept, so the preview stays light. Icon libraries that draw their icons with JavaScript will not show, because the preview does not run scripts.
- **AI explorer**: when the typing ends, an AI takes the pointer and tests the finished page from screenshots: it scrolls through it, hovers and clicks the menu, a hamburger menu, accordions and in-page links, and types into fields. The recording shows real hover states, because `:hover` and `:focus` rules are switched on for the element the pointer is over. The explorer plans its whole tour before recording starts, so waiting for the AI never shows up as dead time in the video. Providers are the same as in ClinLauncher (Anthropic, OpenAI, Google Gemini, OpenRouter, Groq, or any OpenAI-compatible server with its own address) with the same endpoints, headers and default models; the model name is editable, and it must be able to read images. Keys are kept per provider on the device only, and **Test this key** checks the key, model name and answer format. If the key is missing or the API fails, the video is recorded as before.
- A **smart pointer** moves through the video like a real mouse: it hovers near the line being typed, glances at the preview, double-clicks the numbers being tweaked (the only text it highlights), clicks the style.css tab, and shows an I-beam over the code.
- When the typing ends and the finished page is taller than the preview, the **preview scrolls** down and back up before the video ends.
- Long lines **wrap** onto the next row, indented under the line they belong to, so nothing is cut off.
- Save writes the video to **Downloads/VSVid**. It needs no storage permission on Android 10 and newer. If Downloads cannot be written for any reason, the app shows the real reason and opens the system file picker so you can choose where to save.
- Every build is signed with the same key (`app/vsvid.keystore`), so each new APK installs over the last.
- Built on GitHub Actions (`.github/workflows/build-apk.yml`); the APK is in the run's artifacts and the `build-N` release.
- App icon: adaptive icon in `app/src/main/res` (background, foreground and a themed monochrome layer). Source SVG, 512/1024 PNGs and a preview sheet are in `branding/`.


## HTML, CSS and JavaScript

Paste a page with `<style>` and `<script>` blocks. In **Settings > Code layout** pick how it is typed:

- **Embedded** (default): one `index.html`. The `<style>` block is typed first, then the page. As soon as a tag is written the cursor jumps up
  into `<style>` and types the rules for that tag, then comes back for the next tag. Rules for the whole page (`*`, `body`, `:root`) are
  typed right after `<body>`, hover and `::before` rules go with their tag, and an `@keyframes` follows the first rule that uses it. The
  `<script>` is typed last, between `<script>` and `</script>`. The finished file is always your exact code, in your original rule order.
- **Separate files**: `index.html` (with the `<link>` and `<script src>` lines), then the pointer clicks the `style.css` tab, then the
  `script.js` tab.

JavaScript is syntax coloured like the rest and gets the same human typos and fixes.

### The AI tester understands your JavaScript

Your scripts run in a sandboxed frame that cannot touch the app. The AI is given your JS source, then clicks buttons, types into inputs, hovers
and scrolls for real, so handlers, counters, toggles and timers actually run and the video shows the result. After every action it is told
whether the page changed. Bugs it finds (a button that does nothing, a wrong result, a JavaScript error) are listed under **AI test notes**.
Without an AI key your JavaScript still runs and the page is shown after it has run. Canvas drawings are shown too.
