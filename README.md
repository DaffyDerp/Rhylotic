# Libraries 2 (legacy source)

This branch keeps the old Libraries 2 app (com.daffyderp.libraries2) for reference.
Its source never lived in this repo, so it was recovered from the last APK the
owner had (`final.apk`, built 2026-10-21):

- `www/` is the whole WebView front end: `app.js` (one 1.7 MB bundle), `app.css`,
  `index.html`, the Garden renderer, the barcode reader and the fonts.
- `licenses/` are the third-party notices that shipped in the APK.

Left out on purpose: the native AI binaries (llama.cpp, Ollama, Stable Diffusion,
ggml), the 6.8 MB OCR language data and the compiled Java bridge (`classes.dex`).

Rhylotic, the native rewrite with all AI removed, lives on `main`.
The backup format this app wrote is documented in `main:docs/libraries2-format.md`.
