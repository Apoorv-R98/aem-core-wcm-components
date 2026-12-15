<!--
Copyright 2026 Adobe

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
-->
Site Assistant (v1)
====
Floating launcher and chat panel for the Site Assistant service. The component renders a single `<site-assistant>` custom element; all conversation logic lives in the widget bundle and the Site Assistant service.

## Features

### Use Object
The component uses the `com.adobe.cq.wcm.core.components.models.SiteAssistant` Sling model. `sitedefault.html` uses `com.adobe.cq.wcm.core.components.models.SiteAssistantSiteDefault`.

### Conversation history and continuation
The widget opens on a Home screen: a greeting and an explicit "Start conversation" button (no conversation is created until the visitor starts one), with Home and Conversations tabs. The service may supply display hints (`presentation`: launcher label, position, greeting); invalid or missing hints fall back to the widget defaults. The bundled loader also accepts optional `assistantName`, `assistantSubtitle`, `theme` and `promptStarters` fields in `window.SITE_ASSISTANT_CONFIG`; this component does not emit them yet, so the defaults apply. When the service enables follow-up suggestions, an answer can end with one suggested next question the visitor can send with one click. Conversation history is kept in the visitor's browser (`localStorage`, not on the server) for up to 24 hours. An overflow menu offers Expand window, Download transcript and Clear history. A visitor can "Continue this conversation" through a server-signed carry token that holds topics, preferences and a short summary; transcripts are never stored by the service or sent to the model.
The service contract gains optional fields: `carry` (the signed token returned with a turn), `summaryPending` (the summary is still being produced) and `continueFrom` (the carry token a new conversation starts from). Older services that omit them keep working.
Privacy note: scripts of the host page can read the browser-stored history, so the widget should only be used on pages whose scripts are trusted.

### Security model
Everything rendered or exported is display-only: `launcherLabel`, `position`, `greeting` and the validated `apiBase`. The component never renders or exports a key, content source name, provider, profile identifier or credential, and it does not use `ContentAIClient`.

### Edit Dialog Properties
1. `./launcherLabel` - launcher button text, at most 40 characters
2. `./position` - `start` or `end` (default `end`; any other value falls back to `end`)
3. `./greeting` - opening message, at most 280 characters

A value that is too long, or contains a control character, a Unicode line/paragraph separator (U+2028/2029), a bidi or zero-width format character (U+200B-U+200F, U+202A-U+202E, U+2060-U+2064, U+2066-U+2069, U+FEFF) or one of `<`, `>`, `&`, is ignored (not truncated), which matches how the service and the widget treat invalid display hints (the separator/format-character checks are deliberately stricter than the service). All values are escaped by HTL on output.

### Markup
```html
<site-assistant api-base="/api/v1/conversations" launcher-label="Ask us" position="end" greeting="Hello"></site-assistant>
```
Attributes are only present when valid and set. When `apiBase` is unconfigured or invalid, only `<div class="cmp-siteassistant--disabled" hidden></div>` is rendered and no script is included. In edit, design and preview mode the live element is never rendered; the author placeholder is requested (the shared placeholder template draws it in edit and preview) and the widget is not rendered.

### OSGi configuration: `SiteAssistantConfig`
Factory-less configuration PID `com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantConfigServiceImpl` (runmode specific):

| Property | Default | Notes |
|---|---|---|
| `apiBase` | `/api/v1/conversations` | Same-origin path matching `^/[A-Za-z0-9._~/-]{1,200}$`, no `..`, no `//`. Invalid disables the widget. |
| `siteDefaultEnabled` | `false` | Enables the site default (below). |
| `siteDefaultPathPrefixes` | empty (never) | Content/path prefixes, matched on a path segment boundary (`/content/site` matches `/content/site/en`, not `/content/site-old`). Invalid entries are dropped. |
| `adminApiUrl` | empty | Reserved for the future registration pusher; unused. |
| `registrationCredentialRef` | empty | Secret-placeholder reference only, never a secret value; unused. |

TODO(production): the Admin API reachability from AEM as a Cloud Service author is undecided (production design register item 12); the last two properties exist only so the pusher can read them later.

### Site default
Include once in the page footer of the site:
```html
<sly data-sly-include="/apps/core/wcm/components/siteassistant/v1/siteassistant/sitedefault.html"></sly>
```
The server decides. When `siteDefaultEnabled` is true, `apiBase` is valid, the current page's content path (`currentPage.getPath()`) lies under one of the configured `siteDefaultPathPrefixes` and the request path validates, it emits

```html
<script>window.SITE_ASSISTANT_CONFIG = {pathPrefixes: ["/en/home.html"], apiBase: "/api/v1/conversations"};</script>
```

followed by the clientlib. `pathPrefixes` holds exactly ONE entry: the request's own public URI path (`request.getRequestURI()`, the value `window.location.pathname` will have, so Sling mappings are honoured), validated with the strict path pattern `^/[A-Za-z0-9._~/-]{1,200}$` (no `..`, no `//`). If it does not validate (for example it contains `%`, `;` or non-ASCII characters) nothing is emitted: fail safe, a documented limitation. The configured content prefixes are matched server side only and are never sent to the browser. The widget loader (unchanged) matches that single prefix on a segment boundary, never mounts inside the editor (iframe, `/editor.html`, `wcmmode` query or cookie), and mounts at most once, so a page instance (whose element already exists) wins over the site default. Values are escaped with the HTL `scriptString` context.

TODO(production): publish URL mapping is handled by emitting the request path; vanity URLs and dispatcher rewrites must be verified on a real dispatcher setup (the local integration verifies on author only).

`sitedefault.html` emits inline `<script>` blocks. A strict Content Security Policy would block them; verify this on the instance, and production needs a nonce or an external config file.

### Authoring modes
| wcmmode | `siteassistant.html` (component instance) | `sitedefault.html` (site default) |
|---|---|---|
| edit | author placeholder only, no element, no script | config script + clientlib emitted; the loader decides |
| design | no element, no script (the shared placeholder template draws nothing in design) | config script + clientlib emitted; the loader decides |
| preview | no element, no script (the placeholder template shows its placeholder) | config script + clientlib emitted; the loader decides |
| disabled / publish | element + clientlib (or the disabled marker when `apiBase` is invalid) | emitted when active |

Why they differ: a `<site-assistant>` element that is present in the DOM upgrades and renders itself regardless of the loader, so the component instance must not output the element while authoring. The site default outputs no element at all: it emits only the config and the clientlib, and the widget loader (bundled in the clientlib) creates the element itself, and only after its guards pass. The loader does not mount when `window.top !== window` (the Sites editor content frame is an iframe), when the path starts with `/editor.html`, or when `wcmmode` is `edit`, `design` or `preview` in the query string or the `wcmmode` cookie (the editor sets the cookie); it mounts at most once. AEM author renders WCM mode EDIT by default for a direct page view without `wcmmode`, so the server must not suppress the site default in edit mode: the default author view mounts the widget through the site default (and `?wcmmode=disabled` does too), while a component instance shows only its placeholder in edit mode and the widget in disabled/publish.

### OSGi configuration notes
The PID is the class name `com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantConfigServiceImpl`. An invalid `apiBase` or `siteDefaultPathPrefixes` entry is ignored and logged at WARN with the property name only (never the value). No `ui.config` runmode files were added; the local author gets its OSGi configuration at install time. TODO(production): the production design places runmode configs under `ui.config`; add them there.

### Verification on a real instance
Not covered by the unit tests (HTL is only compile-checked). Verify on the instance:
1. Rendered attributes with a hostile dialog value (e.g. `"><img src=x onerror=alert(1)>`, `&`, line separators): the value is dropped or attribute-escaped, no markup breaks out.
2. Instance: placeholder in edit, design and preview, no live element or script in those modes. Site default in the Sites editor: the config script and clientlib are present in the editor frame but NO `<site-assistant>` element is mounted (iframe, `/editor.html` and cookie guards); the same page opened directly (no `wcmmode`, author default EDIT) mounts the widget.
3. Invalid `apiBase`: only `<div class="cmp-siteassistant--disabled" hidden>` and no script or clientlib.
4. The `window.SITE_ASSISTANT_CONFIG` output (one prefix equal to the request path, no configured prefixes) and that its script comes before the clientlib script.
5. Mount-once with a component instance plus the site default on the same page.
6. The clientlib is served from `/etc.clientlibs/...` and loads (CSP, caching).
7. `.model.json` of an instance leaks nothing beyond `launcherLabel`, `position`, `greeting`, `apiBase`, `enabled` and the generic component fields.

### Client libraries
`core.wcm.components.siteassistant.v1` embeds the prebuilt widget bundle `clientlibs/site/js/assistant.iife.js`.

The widget source is NOT in this repository yet. It is built in the `content-ai-site-assistant` repository (`npm run build:clientlib --prefix widget`, output `widget/dist/assistant.iife.js`) and copied here.

- source commit: `5aa929e59d4943cf211f39287639acbf7c10eb00` (branch `main`)
- SHA-256: `228f519d578e2ec0f972d07101cb128d959f5be5fd1712269ff5664dbae67d23`
- the turn locale is the page language (`<html lang>`, when a plausible BCP-47 tag), falling back to the browser language only when the page has none
- the same record is in `clientlibs/site/js/assistant.iife.js.info`

TODO(production): move the widget source and a TypeScript build into this repository.

### BEM Description
```
BLOCK cmp-siteassistant
    MODIFIER cmp-siteassistant--disabled
```
