# The Qibla website

One page, published on GitHub Pages at https://ramezch.github.io/qibla/ whenever a change to it reaches `main`.

To see it on your computer, run `node website/build.mjs` and open `website/_site/index.html`.

- **Google Play button:** put the store address in `playUrl` in `settings.json`. The button then replaces the note about testing.
- **Video:** replace `assets/qibla-demo-wide.mp4` (computers, 16:9) and `assets/qibla-demo-tall.mp4` (phones, 9:16), keeping the names. Then make the still pictures again, once for each file:
  `ffmpeg -y -ss 8 -i qibla-demo-wide.mp4 -frames:v 1 -vf scale=1280:-2 qibla-demo-wide.webp` (use `scale=720:-2` for the tall one).
- **Another language:** copy `text/en.json` to, for example, `text/ar.json`, translate it, and set `code`, `dir` (`rtl` for Arabic and Urdu) and `name`. The page and the language links appear by themselves.
- **Privacy policy:** made from [PRIVACY.md](../PRIVACY.md). Change it there. Google Play links to that file, so it must stay where it is.

The font is Roboto, under the [SIL Open Font License](assets/roboto-license.txt).
