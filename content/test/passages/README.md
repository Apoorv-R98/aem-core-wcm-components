# Local passage UI fixtures

`PassageEnrichmentTest.js` runs the actual v2 component in a browser with mocked search/enrichment HTTP responses. Its six cases test post-dedup ID selection, safe text rendering, ordinary-page alternatives, stale responses, focused targets, query-bearing URL identity, and protection across layout/Load-more rerenders. It does **not** run the Azure model or Content AI backend.

Run the isolated suite from `content/`:

```sh
./node_modules/.bin/karma start karma.passages.conf.js
```

`navigation-fixture/` is an independent native text-fragment mechanism fixture. Serve **only this directory** on loopback; do not serve the repository or credential directory:

```sh
python3 -m http.server 8765 --bind 127.0.0.1 --directory content/test/passages/navigation-fixture
```

Open `http://127.0.0.1:8765/`, click **Open matching return passage**, and compare source-page scroll position with ordinary-page navigation. This fixture uses localhost HTTP, not the production HTTPS/source-fetch policy. It is not an indexed search or a real model demonstration. Do not extrapolate its result to every browser, source or viewer.
