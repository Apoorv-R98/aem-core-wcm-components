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

### Security model
Everything rendered or exported is display-only: `launcherLabel`, `position`, `greeting` and the validated `apiBase`. The component never renders or exports a key, content source name, provider, profile identifier or credential, and it does not use `ContentAIClient`.

### Edit Dialog Properties
1. `./launcherLabel` - launcher button text, at most 40 characters
2. `./position` - `start` or `end` (default `end`; any other value falls back to `end`)
3. `./greeting` - opening message, at most 280 characters

A value that is too long, or contains a control character or one of `<`, `>`, `&`, is ignored (not truncated), which matches how the service and the widget treat invalid display hints. All values are escaped by HTL on output.

### Markup
```html
<site-assistant api-base="/api/v1/conversations" launcher-label="Ask us" position="end" greeting="Hello"></site-assistant>
```
Attributes are only present when valid and set. When `apiBase` is unconfigured or invalid, only `<div class="cmp-siteassistant--disabled" hidden></div>` is rendered and no script is included. In the editor (`wcmmode` edit or design) an author placeholder is shown and the widget is not rendered.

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
When `siteDefaultEnabled` is true, `apiBase` is valid and the current page matches a prefix, it emits `window.SITE_ASSISTANT_CONFIG = {pathPrefixes: [...], apiBase: "..."}` (each value escaped with the HTL `scriptString` context) followed by the clientlib. The widget loader mounts only on a configured prefix, never inside the editor (iframe, `/editor.html`, `wcmmode` query or cookie), and at most once, so a page instance (whose element already exists) wins over the site default.

### Client libraries
`core.wcm.components.siteassistant.v1` embeds the prebuilt widget bundle `clientlibs/site/js/assistant.iife.js`.

The widget source is NOT in this repository yet. It is built in the `content-ai-site-assistant` repository (`npm run build:clientlib --prefix widget`, output `widget/dist/assistant.iife.js`) and copied here.

- source commit: `7c6d1b356daf2073b2e4d45b83e352b176a3f48f` (branch `feat/wknd-assistant-poc`)
- SHA-256: `9788e599ab11a9f0b65f31a8e13a010db4ca51bdb77a5844facf225f0dba2a24`
- the same record is in `clientlibs/site/js/assistant.iife.js.info`

TODO(production): move the widget source and a TypeScript build into this repository.

### BEM Description
```
BLOCK cmp-siteassistant
    MODIFIER cmp-siteassistant--disabled
```
