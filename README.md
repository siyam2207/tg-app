# tg-app

Personal all-in-one Android app: Telegram (via TDLib, built in — no bridge, no Termux) + library + video player.

- **Telegram:** TDLib logs in as you and reads your main channel. Videos stream while they download.
- **Library:** videos are grouped into series by caption/filename (`Show Name - E05`, `Show.Name.S01E05`).
- **Upload:** posts a video to the main channel plus 720p/480p/360p/240p copies (only those below the original), tagged `#720p` etc. Converted on the phone.
- **Quality:** copies with the same title and hashtags show as one video, with a quality chooser in the player.
- **Player:** Media3 ExoPlayer, seek bar, speed buttons, press-and-hold for temporary 2x.
- **Settings:** your `api_id` / `api_hash` (typed in the app, never stored in the repo) and the main channel.

## Getting the APK

Every push runs the **Build APK** GitHub Action. Download the APK from the
[`latest` release](../../releases/tag/latest) (or the workflow run's artifacts) and install it.

## Status

v1 scaffold. Not yet done: forum-topic/sub-channel layout, background uploads.
