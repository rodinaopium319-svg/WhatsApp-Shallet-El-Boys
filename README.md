# واتساب شلة ذا بويز

WhatsApp in the same shell as شلة ذا بويز: a fullscreen Android WebView that loads
WhatsApp's own web client with a desktop identity, so the site serves its desktop
build instead of its mobile one.

## What makes it look like a computer

1. A desktop user agent string, so the site serves its desktop build.
2. The page's viewport is rewritten on the fly from
   `width=device-width,initial-scale=1,maximum-scale=2,shrink-to-fit=no`
   to `width=1920,maximum-scale=1,user-scalable=no,viewport-fit=cover`.
3. `setUseWideViewPort(true)`, `setLoadWithOverviewMode(true)`, `setTextZoom(100)`,
   zoom disabled, so the 1920-wide layout is scaled to fit the screen and cannot
   be pinched.
4. Landscape only, immersive fullscreen, dark window background so no white flash.

## Files

- `app/src/main/java/com/abdo/poliec/wa/the/boy/MainActivity.java`
  The whole app: WebView setup, the user agent, the viewport rewrite in
  `shouldInterceptRequest`, immersive fullscreen, cookie handling, the file
  chooser for attachments, Tab consumed before the WebView can use it for focus
  navigation, and the input-connection re-attach that lets keyboard-based
  auto-typers type into the page.
- `app/src/main/res/raw/inject.js`
  Everything that runs inside the page: one-send-per-press Enter fallback, Tab
  swallow, zoom lock, caret keeper, standing down while the emoji panel is open,
  and adopting text that auto-typers write straight into the page.
- `app/src/main/res/mipmap-*/ic_launcher.png`
  The launcher icon, all five densities.

## Login

WhatsApp Web needs to be paired from a phone that already has WhatsApp: scan the
QR with the phone, or use "Link with phone number" on the computer side. The app
does not register numbers and cannot link devices itself.

## Build

GitHub Actions (`build-apk`): unpacks `project.zip` if it is still present, builds
`assembleRelease` with the debug signing key, uploads the APK as an artifact, and
on a manual run publishes it to the `latest` release. The same run commits the
unpacked source back to the repository.

## Not official

Unofficial client: it is WhatsApp's own web page inside a WebView. Using
unofficial clients can get a number banned, so treat it as your own risk.
