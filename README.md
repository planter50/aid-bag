# Aid Bag

An offline medical encyclopedia for Android. It holds about 70,000 medical articles from the English Wikipedia, with their pictures, inside one app.

**[Download the APK](https://github.com/planter50/aid-bag/releases/download/android-test/aid-bag-test.apk)** (about 1.9 GB, Android 8 or newer)

- **Fully offline.** The app has no internet permission, so it cannot load or send anything.
- **Search** as you type by name, common name, drug brand or misspelling, and search the full text of every article.
- **First aid** shortcuts, and 18 topics with the most important articles first.
- Saved articles, history, contents, find in article, text size, dark colors, zoomable pictures.
- Select text in another app and choose "Look up in Aid Bag".

## Read this first

In an emergency, call 911 or your local number. Aid Bag is a reference and **not medical advice**. Volunteers write its articles, which can be wrong or out of date. No doctor has checked this app.

## How it works

GitHub Actions downloads `wikipedia_en_medicine_maxi_2026-10.zim` from [Kiwix](https://kiwix.org), makes a title index from it (`tools/build_index.py`), builds the app, and packs the file into the APK uncompressed (`tools/pack.sh`), so it takes up its space only once. The app reads it with [libzim](https://github.com/openzim/libzim). `Index.java` finds names and typing mistakes, `Api.java` answers the screens, and the screens are plain HTML in `app/src/main/assets/app`.

For a newer Wikipedia, change `ZIM` and `ZIM_SHA` in `.github/workflows/android.yml` and the date in `app.js`.

`tests/Mock.java` runs the same search code on a computer. `tests/device.mjs` tests the full APK on emulators without a network.

## Licenses

The app is under the GNU GPL 3 (see `LICENSE`), because it includes libzim's Android library. Wikipedia's text is under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), and each article links to its original and authors. Pictures have their own free licenses, listed on Wikipedia. The font is Archivo, under the SIL Open Font License.

Not affiliated with or endorsed by Wikipedia, the Wikimedia Foundation or Kiwix.
