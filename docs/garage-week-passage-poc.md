# Garage Week website passage post-processing POC

This branch adds an opt-in local experiment to **Content AI Search v2**. Normal results render first; a separate component-bound `.passages.json` request validates up to three displayed IDs against a repeated first-page search. The service reads only explicitly approved public HTTPS HTML pages, asks Azure OpenAI to select a server-owned passage ID, validates its quote against a full captured-page representation, and returns an excerpt/text-fragment link.

No ingestion or Elasticsearch schema change. No PDFs, Office, media, headless rendering, login-page scraping, or generative sentence citations. Existing result IDs, ranking, data, pagination and generation endpoints stay unchanged. Unmatched, ambiguous, expired and failed results retain ordinary navigation.

## Enablement is local and separately approved

The endpoint rejects non-loopback remote addresses. **Bind the AEM instance to loopback and do not expose it through a proxy/tunnel.** This guard is not a production authorization policy; that design remains deferred. Both switches default off:

1. The v2 author dialog's **Garage Week: enrich website result passages (local POC)** checkbox stores `passageEnrichmentEnabled`.
2. Server PID `com.adobe.cq.wcm.core.components.internal.services.contentai.passage.PassageEnrichmentService` requires `enabled`, approved `sourceOrigins` (exact HTTPS origins), approved `contentSources` (ACQUISITION names), and `credentialFile` (absolute local path).

Configure the normal Content AI client independently. Its public-source API key is never forwarded to source pages or Azure. Source origins and model destination/data transfer must be approved before enabling real requests. No deployment or real calls were made during implementation.

## Azure settings

The empty file prepared for this user is outside Git at:

`~/.config/contentai-garage-week/azure-openai.properties`

Populate it locally, never in chat or a tracked AEM configuration:

```properties
azure.endpoint=
azure.deployment=
azure.apiVersion=
azure.apiKey=
```

`azure.endpoint` must be the approved resource base URL (`https://<resource>.openai.azure.com`, optional root slash), without paths, query, user-info or custom port. The deployment name and supported API version are explicit inputs. The adapter uses Azure deployment-based chat completions with JSON-object responses and `max_completion_tokens=128`; it omits `temperature`/`max_tokens`, which reasoning-model deployments reject. Select a deployment supporting this API contract. An incompatible deployment fails softly; no automatic provider fallback occurs.

The file must have POSIX mode `0600` and its immediate parent `0700`. The loader rejects symlink files and oversized input; unsupported permission platforms fail closed. A single matching pair of outer quotes is accepted for property values, and dotted deployment names are supported. **This is restricted plaintext, not encryption.** Point the server's `credentialFile` at that file; do not copy it into the repository, clientlib, content package, screenshots or logs. Missing/invalid settings leave the server experiment disabled. Restart/reconfigure the service after changing settings.

## Limits and known behavior

- Three displayed IDs; IDs are server-validated, never treated as URLs.
- Ten seconds shared from servlet entry, including repeated search; two active workers with no waiting queue. Expiry aborts registered HTTP requests.
- Public-address validation and connection-bound DNS; redirects/cookies/automatic retries disabled for source/model transport.
- HTML capped at 512 KiB decoded; candidates capped at 40/12,000 characters; quote 160 code points, displayed excerpt 400, target URL 2,048 characters.
- Full-body matching context remains separate from the model candidate budget. Server HTML cannot prove CSS/hydrated browser visibility; dynamic pages remain unsupported.
- Existing router hashes fall back. Browser text-fragment support and page changes can still prevent targeting. A click is not success telemetry.
- UI updates are generation/source guarded and preserve focused/interacted targets. Original search data is not mutated; layout/Load more can re-render already enriched initial records without another model request.
- Automatic top-up may introduce IDs outside the repeated backend first page; those IDs are skipped, not replaced. No additional cursor retrieval is performed for enrichment.
- A custom `ContentAIClient` implementation without the new internal deadline-aware seam is not supported by this POC.

## Back/Forward and result-state recovery

Completed passage links now survive interaction, layout rerenders, Load more and browser history return. A result interacted with before enrichment keeps its original target; a result already enriched before interaction keeps that accepted passage target. Pagination no longer invalidates pending same-query enrichment.

Opted-in v2 instances save entry-local recovery data in `history.state`, not URL parameters or local/session storage. Snapshots are scoped to component/configuration, versioned, limited to 100 results/200,000 serialized characters and five minutes for cold restoration. Normal cold restore preserves accepted links, query, layout, loaded count and cursors without another model call. Invalid/expired or changed-source state is ignored; oversized entries retain a query-only fallback and re-search once. Browser history is not a secret store; source/model credentials are never included. Other application history state is preserved.

Pending passage fetches are canceled on departure and resumed once after BFCache return; late callbacks cannot overwrite a new query. Completed BFCache documents are not needlessly rerendered or re-enriched. Later Load-more cards still do not receive new model calls under the first-three-results POC scope.

Live Chrome verification retained three generated links and twenty loaded cards across Back/Forward, layout changes, Load more and cold reload, with zero additional enrichment requests. Current verification: 1,284 Java tests and **19 isolated browser UI tests**, all passing; the full frontend suite is still blocked by the known missing `derequire` dependency. Detailed evidence: `/Users/apoorvr/Documents/ContentAI/07-navigation-history-regression-test.md`.

## Verification

Java:

```sh
mvn -o -pl bundles/core -am clean test
```

Use `clean` because this project's JaCoCo instrumentation can leave target classes that produce spurious SpotBugs findings on incremental reruns. No security scan suppression was added.

Browser UI fixtures:

```sh
cd content
./node_modules/.bin/karma start karma.passages.conf.js
```

After the fresh-review fixes, the full core bundle suite passed **1,281 tests with no skips**, and the isolated real-DOM browser suite passed **6 tests**. The new regressions cover quote/context alignment for long paragraphs, `<br>` word separation, lifecycle HTTP abortion, and interaction protection across layout/Load-more rerenders. The standard `npm test -- --single-run --browsers ChromeHeadless` command stopped during the existing data-layer build because the reused dependency tree lacked `derequire`; the full frontend suite is **not verified**. Guardrails preceding that build passed.

In the initial separate fixture check, Playwright's interaction backend timed out twice on the visible link and keyboard activation did not navigate. That check did not verify native landing, and the fixture server was stopped. The later approved live test below supersedes that gap for one WKND result only. Do not report URL construction or a mocked-HTTP UI test as evidence that the browser landed on the correct passage.

The browser unit fixtures mock HTTP responses; Java tests mock source/Azure network boundaries. A subsequent explicitly approved live run on local 8081 used the real Content AI source, fetched public WKND HTML, and returned one Azure-selected excerpt and fragment link. Native Playwright link activation confirmed scrolling/highlighting for that Mont Blanc result in Chrome 155, with ordinary-URL comparison. See `/Users/apoorvr/Documents/ContentAI/06-live-playwright-test.md` for exact evidence and initial blocked runs. This does not establish corpus-wide relevance, cost/latency budgets, every-result enrichment, or universal browser support. Current automated totals are 1,284 Java tests and seven isolated browser UI tests, all passing.
