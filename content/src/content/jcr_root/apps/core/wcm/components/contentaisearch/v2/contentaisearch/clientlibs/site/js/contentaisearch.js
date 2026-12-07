/*******************************************************************************
 * Copyright 2026 Adobe
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 ******************************************************************************/
(function() {
    "use strict";

    var NS = "cmp";
    var IS = "contentaisearch";
    var LOADING_DISPLAY_DELAY = 300;
    var TAB_COOKIE_NAME = "cmp-contentaisearch-tab";
    var TAB_RESULTS = "search-results";
    var TAB_AI = "ai-mode";
    var MAX_TOP_UP_REQUESTS = 3;
    var PASSAGE_CLIENT_TIMEOUT_MS = 20000;

    var selectors = {
        self: "[data-" + NS + '-is="' + IS + '"]',
        item: {
            self: "[data-" + NS + "-hook-" + IS + '="item"]',
            title: "[data-" + NS + "-hook-" + IS + '="itemTitle"]',
            description: "[data-" + NS + "-hook-" + IS + '="itemDescription"]',
            image: "[data-" + NS + "-hook-" + IS + '="itemImage"]',
            imagePlaceholder: "[data-" + NS + "-hook-" + IS + '="itemImagePlaceholder"]'
        },
        source: {
            link: "[data-" + NS + "-hook-" + IS + '="sourceLink"]',
            text: "[data-" + NS + "-hook-" + IS + '="sourceText"]'
        }
    };

    function toggleShow(element, show) {
        if (element) {
            if (show !== false) {
                element.style.display = "block";
                element.removeAttribute("hidden");
            } else {
                element.style.display = "none";
                element.setAttribute("hidden", "hidden");
            }
        }
    }

    // eslint-disable-next-line no-unused-vars
    function getCookie(name) {
        var match = document.cookie.match(new RegExp("(?:^|; )" + name + "=([^;]*)"));
        return match ? decodeURIComponent(match[1]) : null;
    }

    function setCookie(name, value) {
        var oneYearSeconds = 365 * 24 * 60 * 60;
        document.cookie = name + "=" + encodeURIComponent(value) +
            "; path=/; max-age=" + oneYearSeconds + "; SameSite=Lax; Secure";
    }

    function ContentAISearch(element) {
        this._element = element;
        this._cacheElements();
        this._resourcePath = this._resolveResourcePath();
        // Sightly renders boolean-typed attributes as bare (present when true, omitted
        // when false) rather than as the literal string "true" - hasAttribute is the
        // correct read here, matching the convention used elsewhere in this codebase
        // (e.g. data-cmp-data-layer-enabled), not a getAttribute() === "true" string
        // comparison, which would always evaluate to false against real HTL output.
        this._aiSearchModeEnabled = this._element.hasAttribute("data-cmp-ai-search-mode-enabled");
        var passageFlag = this._element.getAttribute("data-cmp-passage-enrichment-enabled");
        this._passageEnabled = passageFlag !== null && (passageFlag === "" || passageFlag === "true");
        this._passageController = null;
        this._passageRecords = [];
        this._passageProtected = Object.create(null);
        this._passageApplied = Object.create(null);
        this._passageGeneration = 0;
        this._passagePending = false;
        this._passageSettled = false;
        this._resumePassages = false;
        this._resultsLayout = this._element.getAttribute("data-cmp-results-layout") === "list" ? "list" : "card";
        this._currentQuery = "";
        this._allResults = [];
        this._hasMore = false;
        this._sourceCursors = {};
        this._pageSize = 0;
        this._visibleCount = 0;
        this._resultsRequestId = 0;
        this._genSearchRequestId = 0;
        this._pendingResultsQuery = null;
        this._pendingGenSearchQuery = null;
        this._activeTab = TAB_RESULTS;

        var component = this;
        if (this._elements.results) {
            ["focusin", "pointerdown", "keydown"].forEach(function(eventName) {
                this._elements.results.addEventListener(eventName, function(event) {
                    var item = event.target.closest && event.target.closest(selectors.item.self);
                    if (item) {
                        item.setAttribute("data-passage-interacted", "true");
                        var key = JSON.stringify([item.getAttribute("data-passage-result-id"),
                            item.getAttribute("data-passage-original-url")]);
                        if (component._passageProtected[key] === undefined) {
                            component._passageProtected[key] = component._passageApplied[key] || true;
                            component._saveSearchHistory();
                        }
                    }
                });
            }, this);
        }

        this._applyLayoutClass();
        this._syncLayoutButtons();
        if (this._aiSearchModeEnabled) {
            this._syncActiveTabFromDom();
        }

        if (this._elements.input) {
            this._elements.input.addEventListener("input", this._onInput.bind(this));
        }
        if (this._elements.clear) {
            this._elements.clear.addEventListener("click", this._onClearClick.bind(this));
        }
        if (this._elements.retry) {
            this._elements.retry.addEventListener("click", this._onRetry.bind(this));
        }
        if (this._elements.layoutCard) {
            this._elements.layoutCard.addEventListener("click", this._onLayoutCard.bind(this));
        }
        if (this._elements.layoutList) {
            this._elements.layoutList.addEventListener("click", this._onLayoutList.bind(this));
        }
        if (this._elements.loadMore) {
            this._elements.loadMore.addEventListener("click", this._onLoadMore.bind(this));
        }
        if (this._elements.form) {
            this._elements.form.addEventListener("submit", this._onFormSubmit.bind(this));
        }
        if (this._elements.tabSearchResults) {
            this._elements.tabSearchResults.addEventListener("click", this._onTabResultsClick.bind(this));
            this._elements.tabSearchResults.addEventListener("keydown", this._onTabKeydown.bind(this));
        }
        if (this._elements.tabAiMode) {
            this._elements.tabAiMode.addEventListener("click", this._onTabAiClick.bind(this));
            this._elements.tabAiMode.addEventListener("keydown", this._onTabKeydown.bind(this));
        }
        if (this._passageEnabled) {
            this._pageHideListener = this._onPassagePageHide.bind(this);
            this._pageShowListener = this._onPassagePageShow.bind(this);
            window.addEventListener("pagehide", this._pageHideListener);
            window.addEventListener("pageshow", this._pageShowListener);
            this._restoreSearchHistory();
        }
    }

    ContentAISearch.prototype._cacheElements = function() {
        this._elements = {};
        var hooks = this._element.querySelectorAll("[data-" + NS + "-hook-" + IS + "]");
        for (var i = 0; i < hooks.length; i++) {
            var hook = hooks[i];
            var key = hook.dataset[NS + "Hook" + IS.charAt(0).toUpperCase() + IS.slice(1)];
            this._elements[key] = hook;
        }
    };

    ContentAISearch.prototype._resolveResourcePath = function() {
        return this._element.getAttribute("data-cmp-resource-path");
    };

    ContentAISearch.prototype._applyLayoutClass = function() {
        this._element.classList.remove("cmp-contentaisearch--card", "cmp-contentaisearch--list");
        this._element.classList.add(this._resultsLayout === "list" ? "cmp-contentaisearch--list" : "cmp-contentaisearch--card");
    };

    ContentAISearch.prototype._syncLayoutButtons = function() {
        var isList = this._resultsLayout === "list";
        if (this._elements.layoutCard) {
            this._elements.layoutCard.setAttribute("aria-pressed", isList ? "false" : "true");
        }
        if (this._elements.layoutList) {
            this._elements.layoutList.setAttribute("aria-pressed", isList ? "true" : "false");
        }
    };

    ContentAISearch.prototype._getActiveItemTemplate = function() {
        return this._resultsLayout === "list" ? this._elements.itemTemplateList : this._elements.itemTemplateCard;
    };

    ContentAISearch.prototype._onLayoutCard = function() {
        if (this._resultsLayout === "card") {
            return;
        }
        this._resultsLayout = "card";
        this._applyLayoutClass();
        this._syncLayoutButtons();
        this._renderResults();
    };

    ContentAISearch.prototype._onLayoutList = function() {
        if (this._resultsLayout === "list") {
            return;
        }
        this._resultsLayout = "list";
        this._applyLayoutClass();
        this._syncLayoutButtons();
        this._renderResults();
    };

    // Reads whatever the HTL's synchronous pre-paint script already applied to the
    // DOM (aria-selected on the AI Mode tab) rather than re-reading the cookie here -
    // a single source of truth for "what's the initial tab" instead of two places
    // that could disagree.
    ContentAISearch.prototype._syncActiveTabFromDom = function() {
        if (this._elements.tabAiMode && this._elements.tabAiMode.getAttribute("aria-selected") === "true") {
            this._activeTab = TAB_AI;
        }
    };

    ContentAISearch.prototype._onTabResultsClick = function() {
        this._activateTab(TAB_RESULTS, true);
    };

    ContentAISearch.prototype._onTabAiClick = function() {
        this._activateTab(TAB_AI, true);
    };

    ContentAISearch.prototype._onTabKeydown = function(event) {
        if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") {
            return;
        }
        event.preventDefault();
        var next = this._activeTab === TAB_RESULTS ? TAB_AI : TAB_RESULTS;
        this._activateTab(next, true);
        var nextElement = next === TAB_AI ? this._elements.tabAiMode : this._elements.tabSearchResults;
        if (nextElement) {
            nextElement.focus();
        }
    };

    ContentAISearch.prototype._activateTab = function(tab, persist) {
        if (tab === this._activeTab) {
            return;
        }
        this._activeTab = tab;
        var showAi = tab === TAB_AI;

        if (this._elements.tabAiMode) {
            this._elements.tabAiMode.setAttribute("aria-selected", showAi ? "true" : "false");
            this._elements.tabAiMode.setAttribute("tabindex", showAi ? "0" : "-1");
        }
        if (this._elements.tabSearchResults) {
            this._elements.tabSearchResults.setAttribute("aria-selected", showAi ? "false" : "true");
            this._elements.tabSearchResults.setAttribute("tabindex", showAi ? "-1" : "0");
        }
        toggleShow(this._elements.panelAiMode, showAi);
        toggleShow(this._elements.panelSearchResults, !showAi);

        if (persist) {
            setCookie(TAB_COOKIE_NAME, tab);
        }
    };

    ContentAISearch.prototype._onInput = function() {
        this._syncClearButton();
        // Backspacing a query down to empty (without submitting or hitting the
        // explicit clear button) should also clear stale results/summary - otherwise
        // an emptied field is left showing results for whatever was last submitted.
        if (!this._elements.input.value) {
            this._clearResults();
        }
    };

    ContentAISearch.prototype._onFormSubmit = function(event) {
        event.preventDefault();
        this._runQuery();
    };

    ContentAISearch.prototype._syncClearButton = function() {
        var hasValue = this._elements.input && this._elements.input.value.length > 0;
        toggleShow(this._elements.clear, hasValue);
    };

    ContentAISearch.prototype._onClearClick = function() {
        if (this._elements.input) {
            this._elements.input.value = "";
        }
        toggleShow(this._elements.clear, false);
        this._clearResults();
    };

    ContentAISearch.prototype._onLoadMore = function() {
        this._runLoadMore();
    };

    ContentAISearch.prototype._onRetry = function() {
        var query = this._elements.input.value;
        if (this._pendingGenSearchQuery === query) {
            return;
        }
        this._runGenSearch(query);
    };

    ContentAISearch.prototype._runQuery = function() {
        var query = this._elements.input.value;
        if (!query) {
            this._currentQuery = query;
            this._clearResults();
            return;
        }
        if (query === this._currentQuery &&
            (this._pendingResultsQuery === query || this._pendingGenSearchQuery === query)) {
            return;
        }
        this._currentQuery = query;
        this._runResultsSearch(query);
        if (this._aiSearchModeEnabled) {
            this._runGenSearch(query);
        }
    };

    ContentAISearch.prototype._clearResults = function() {
        this._setResultsLoading(false);
        if (this._passageController) {
            this._passageController.abort();
        }
        this._passageRecords = [];
        this._passageProtected = Object.create(null);
        this._passageApplied = Object.create(null);
        this._passageGeneration++;
        this._passagePending = false;
        this._passageSettled = false;
        this._resumePassages = false;
        this._currentQuery = "";
        this._allResults = [];
        this._hasMore = false;
        this._sourceCursors = {};
        this._resultsRequestId++;
        this._genSearchRequestId++;
        this._pendingResultsQuery = null;
        this._pendingGenSearchQuery = null;
        if (this._elements.results) {
            this._elements.results.innerHTML = "";
        }
        toggleShow(this._elements.resultsSection, false);
        toggleShow(this._elements.loadMore, false);
        toggleShow(this._elements.summary, false);
        toggleShow(this._elements.summaryLoading, false);
        toggleShow(this._elements.error, false);
        this._saveSearchHistory();
    };

    ContentAISearch.prototype._setSummaryLoading = function(show) {
        toggleShow(this._elements.summaryLoading, show);
        if (this._elements.summaryLoading) {
            if (show) {
                this._elements.summaryLoading.setAttribute("aria-busy", "true");
            } else {
                this._elements.summaryLoading.removeAttribute("aria-busy");
            }
        }
    };

    ContentAISearch.prototype._hideSummaryLoading = function(startTime, callback) {
        var elapsed = Date.now() - startTime;
        var delay = Math.max(0, LOADING_DISPLAY_DELAY - elapsed);
        var self = this;
        setTimeout(function() {
            self._setSummaryLoading(false);
            if (callback) {
                callback();
            }
        }, delay);
    };

    ContentAISearch.prototype._setResultsLoading = function(show) {
        if (!this._elements.resultsLoading) {
            return;
        }
        if (show) {
            toggleShow(this._elements.resultsSection, false);
            this._elements.resultsLoading.setAttribute("aria-busy", "true");
        } else {
            this._elements.resultsLoading.removeAttribute("aria-busy");
        }
        toggleShow(this._elements.resultsLoading, show);
    };

    ContentAISearch.prototype._runResultsSearch = function(query) {
        var self = this;
        this._setResultsLoading(false);
        if (this._passageController) {
            this._passageController.abort();
        }
        this._passageRecords = [];
        this._passageProtected = Object.create(null);
        this._passageApplied = Object.create(null);
        this._passageGeneration++;
        this._passagePending = false;
        this._passageSettled = false;
        this._resumePassages = false;
        var requestId = ++this._resultsRequestId;
        this._pendingResultsQuery = query;
        this._queryScope = this._historyScope();
        this._saveSearchHistory();
        var url = this._resourcePath + ".search.json?q=" + encodeURIComponent(query);
        this._fetchJson(url)
            .then(function(data) {
                if (requestId !== self._resultsRequestId) {
                    return;
                }
                self._storeResults(data);
                // The server returns the configured results size per page, so that raw count is
                // the target to restore after duplicates are dropped.
                self._pageSize = ((data && data.results) || []).length;
                self._visibleCount = self._pageSize;
                return self._topUpResults(requestId, self._pageSize, MAX_TOP_UP_REQUESTS)
                    .then(function() {
                        if (requestId !== self._resultsRequestId) {
                            return;
                        }
                        if (!self._passageEnabled) {
                            self._renderResults();
                            return;
                        }
                        // Hold the whole result set until navigation links are ready, then show it at once.
                        self._setResultsLoading(true);
                        return self._enrichPassages(query).then(function() {
                            if (requestId === self._resultsRequestId) {
                                self._setResultsLoading(false);
                                self._renderResults();
                            }
                        });
                    });
            })
            .catch(function() {
                if (requestId !== self._resultsRequestId) {
                    return;
                }
                self._setResultsLoading(false);
                self._allResults = [];
                self._hasMore = false;
                self._sourceCursors = {};
                if (self._elements.results) {
                    self._elements.results.innerHTML = "";
                }
                toggleShow(self._elements.resultsSection, false);
                toggleShow(self._elements.loadMore, false);
            })
            .then(function() {
                if (requestId !== self._resultsRequestId) {
                    return;
                }
                self._pendingResultsQuery = null;
                self._saveSearchHistory();
            });
    };

    ContentAISearch.prototype._storeResults = function(data, append) {
        var results = (data && data.results) || [];
        if (!append) {
            this._allResults = results;
        } else {
            var existingIds = {};
            var self = this;
            this._allResults.forEach(function(result) {
                if (result && result.id) {
                    existingIds[result.id] = true;
                }
            });
            results.forEach(function(result) {
                if (result && result.id && !existingIds[result.id]) {
                    self._allResults.push(result);
                    existingIds[result.id] = true;
                }
            });
            this._allResults.sort(function(a, b) {
                return (b.score || 0) - (a.score || 0);
            });
        }
        this._allResults = this._deduplicateResults(this._allResults);
        this._hasMore = !!(data && data.hasMore);
        this._sourceCursors = (data && data.sourceCursors) || {};
    };

    ContentAISearch.prototype._fetchLoadMorePage = function(query) {
        return this._fetchJson(this._resourcePath + ".search.json?q=" + encodeURIComponent(query) +
            "&cursors=" + encodeURIComponent(JSON.stringify(this._sourceCursors)));
    };

    // Dropping duplicates can leave a page short of the configured results size;
    // pull follow-up pages (bounded) until it is filled or the index is exhausted.
    ContentAISearch.prototype._topUpResults = function(requestId, targetCount, remaining) {
        var self = this;
        if (remaining <= 0 || !this._hasMore || this._allResults.length >= targetCount ||
                requestId !== this._resultsRequestId) {
            return Promise.resolve();
        }
        return this._fetchLoadMorePage(this._currentQuery)
            .then(function(data) {
                if (requestId !== self._resultsRequestId) {
                    return;
                }
                self._storeResults(data, true);
                return self._topUpResults(requestId, targetCount, remaining - 1);
            })
            .catch(function() {
                // Keep what we already have.
            });
    };

    ContentAISearch.prototype._runLoadMore = function() {
        var hasBuffered = this._allResults.length > this._visibleCount;
        if ((!this._hasMore && !hasBuffered) || !this._currentQuery) {
            return;
        }
        var self = this;
        var requestId = ++this._resultsRequestId;
        if (this._elements.loadMore) {
            this._elements.loadMore.disabled = true;
        }
        var targetCount = Math.min(this._visibleCount, this._allResults.length) + this._pageSize;
        this._visibleCount = targetCount;
        this._topUpResults(requestId, targetCount, MAX_TOP_UP_REQUESTS)
            .then(function() {
                if (requestId === self._resultsRequestId) {
                    self._renderResults();
                }
            })
            .catch(function() {
                // A failed page fetch shouldn't leave "Load More" stuck disabled forever.
            })
            .then(function() {
                if (requestId !== self._resultsRequestId) {
                    return;
                }
                if (self._elements.loadMore) {
                    self._elements.loadMore.disabled = false;
                }
            });
    };

    ContentAISearch.prototype._runGenSearch = function(query) {
        var self = this;
        var genSearchStart = Date.now();
        var requestId = ++this._genSearchRequestId;
        this._pendingGenSearchQuery = query;
        toggleShow(this._elements.error, false);
        toggleShow(this._elements.summary, false);
        this._setSummaryLoading(true);
        this._fetchJson(this._resourcePath + ".gensearch.json?q=" + encodeURIComponent(query))
            .then(function(data) {
                if (requestId !== self._genSearchRequestId) {
                    return;
                }
                self._hideSummaryLoading(genSearchStart, function() {
                    if (requestId !== self._genSearchRequestId) {
                        return;
                    }
                    self._pendingGenSearchQuery = null;
                    self._renderSummary(data, requestId);
                });
            })
            .catch(function() {
                if (requestId !== self._genSearchRequestId) {
                    return;
                }
                self._hideSummaryLoading(genSearchStart, function() {
                    if (requestId !== self._genSearchRequestId) {
                        return;
                    }
                    self._pendingGenSearchQuery = null;
                    toggleShow(self._elements.error, true);
                });
            });
    };

    ContentAISearch.prototype._fetchJson = function(url) {
        return fetch(url).then(function(response) {
            if (!response.ok) {
                throw new Error("Request to " + url + " failed with status " + response.status);
            }
            return response.json();
        });
    };

    ContentAISearch.prototype._getItemMetadata = function(item) {
        return (item && item.data && item.data.metadata) || {};
    };

    function resolveMetadataUrl(metadata, fallbackUrl) {
        var m = metadata || {};
        return m.url || m.source || fallbackUrl || "";
    }

    ContentAISearch.prototype._resolveItemLabel = function(item) {
        if (!item) {
            return "";
        }
        var data = item.data || {};
        var metadata = data.metadata || {};
        if (metadata.title) {
            return metadata.title;
        }
        if (data.title) {
            return data.title;
        }
        if (data.name) {
            return data.name;
        }
        if (metadata.description) {
            return metadata.description;
        }
        if (data.text) {
            var headingMatch = String(data.text).match(/^#\s+(.+)$/m);
            if (headingMatch) {
                return headingMatch[1].trim();
            }
        }
        var url = resolveMetadataUrl(metadata, data.source);
        if (url) {
            return this._labelFromUrl(url);
        }
        return item.id || "";
    };

    ContentAISearch.prototype._resolveItemDescription = function(item) {
        var metadata = this._getItemMetadata(item);
        if (metadata.description) {
            return metadata.description;
        }
        var data = (item && item.data) || {};
        if (data.text) {
            var text = String(data.text).replace(/^#\s+.+\n+/m, "").trim();
            text = text.replace(/\[([^\]]+)\]\([^)]+\)/g, "$1");
            text = text.replace(/[*_`#]/g, "");
            return text;
        }
        return "";
    };

    ContentAISearch.prototype._resolveItemImage = function(item) {
        var metadata = this._getItemMetadata(item);
        var rawMetadata = metadata.meta;
        var image = metadata.image ||
            (rawMetadata && typeof rawMetadata === "object" ? rawMetadata.image : "");
        if (image && this._isSafeUrl(image)) {
            return image;
        }
        return "";
    };

    ContentAISearch.prototype._resolveResultIdentity = function(item) {
        var metadata = this._getItemMetadata(item);
        var data = (item && item.data) || {};
        var url = resolveMetadataUrl(metadata, data.source);
        var image = this._resolveItemImage(item);
        // Image-less results (e.g. nav/footer anchors like page.html#sign-in) collapse
        // by page + text; image-backed results keep the fragment as a differentiator.
        var prefix = image ? "content:" : "image-less:";
        var suffix = image ? "" : "|" + this._resolveImageLessIdentity(item);
        if (!url || !this._isSafeUrl(url)) {
            return image ? "content-image:" + image : "image-less:" +
                this._resolveImageLessIdentity(item);
        }
        try {
            var parsed = new URL(url, window.location.origin);
            if (!image) {
                parsed.hash = "";
            }
            parsed.pathname = parsed.pathname.replace(/\/+$/, "") || "/";
            parsed.hostname = parsed.hostname.toLowerCase();
            if ((parsed.protocol === "http:" && parsed.port === "80") ||
                    (parsed.protocol === "https:" && parsed.port === "443")) {
                parsed.port = "";
            }
            return prefix + parsed.href + suffix;
        } catch (e) {
            return prefix + String(url).replace(/\/+$/, "").toLowerCase() + suffix;
        }
    };

    ContentAISearch.prototype._resolveImageLessIdentity = function(item) {
        var title = this._resolveItemLabel(item);
        var description = this._resolveItemDescription(item);
        return String(title + "|" + description)
            .replace(/\s+/g, " ")
            .trim()
            .toLowerCase();
    };

    ContentAISearch.prototype._deduplicateResults = function(results) {
        var self = this;
        var uniqueResults = [];
        var resultIndexes = {};
        results.forEach(function(result) {
            var identity = self._resolveResultIdentity(result);
            if (!identity) {
                uniqueResults.push(result);
                return;
            }
            var existingIndex = resultIndexes[identity];
            if (existingIndex === undefined) {
                resultIndexes[identity] = uniqueResults.length;
                uniqueResults.push(result);
                return;
            }
            var existing = uniqueResults[existingIndex];
            var existingHasImage = !!self._resolveItemImage(existing);
            var resultHasImage = !!self._resolveItemImage(result);
            var existingScore = Number(existing && existing.score) || 0;
            var resultScore = Number(result && result.score) || 0;
            if ((resultHasImage && !existingHasImage) ||
                    (resultHasImage === existingHasImage && resultScore > existingScore)) {
                uniqueResults[existingIndex] = result;
            }
        });
        return uniqueResults;
    };

    ContentAISearch.prototype._resolveHitLabel = function(hit) {
        if (!hit) {
            return "";
        }
        var metadata = hit.metadata || {};
        if (metadata.title) {
            return metadata.title;
        }
        var url = resolveMetadataUrl(metadata, hit.source);
        if (url) {
            return this._labelFromUrl(url);
        }
        return hit.id || "";
    };

    ContentAISearch.prototype._labelFromUrl = function(url) {
        try {
            var parsed = new URL(url, window.location.origin);
            var segments = parsed.pathname.split("/").filter(Boolean);
            if (segments.length) {
                var slug = decodeURIComponent(segments[segments.length - 1])
                    .replace(/\.(html?|php|aspx?)$/i, "")
                    .replace(/[-_]+/g, " ")
                    .trim();
                if (slug) {
                    return slug.replace(/\S+/g, function(word) {
                        return word.charAt(0).toUpperCase() + word.slice(1).toLowerCase();
                    });
                }
            }
        } catch (e) {
            // fall through
        }
        return url;
    };

    ContentAISearch.prototype._populateItemNode = function(root, item) {
        var metadata = this._getItemMetadata(item);
        var url = resolveMetadataUrl(metadata, item && item.data && item.data.source);
        var title = this._resolveItemLabel(item);
        var description = this._resolveItemDescription(item);
        var image = this._resolveItemImage(item);
        var itemRoot = root.querySelector(selectors.item.self);
        var titleNode = root.querySelector(selectors.item.title);
        var descriptionNode = root.querySelector(selectors.item.description);
        var imageNode = root.querySelector(selectors.item.image);
        var placeholderNode = root.querySelector(selectors.item.imagePlaceholder);

        if (titleNode) {
            titleNode.textContent = title;
        }
        if (descriptionNode) {
            if (description) {
                descriptionNode.textContent = description;
                // Not toggleShow(): it sets an inline style="display: block", which
                // (being more specific than a stylesheet class rule) would permanently
                // clobber the __card-description/__row-description CSS's
                // "display: -webkit-box", silently breaking the line-clamp truncation.
                // Just clearing "hidden" lets that stylesheet display value apply.
                descriptionNode.removeAttribute("hidden");
            } else {
                descriptionNode.textContent = "";
                descriptionNode.setAttribute("hidden", "hidden");
            }
        }
        if (imageNode && placeholderNode) {
            if (image) {
                imageNode.setAttribute("src", image);
                toggleShow(imageNode, true);
                toggleShow(placeholderNode, false);
            } else {
                imageNode.removeAttribute("src");
                toggleShow(imageNode, false);
                toggleShow(placeholderNode, true);
            }
        }
        if (itemRoot) {
            itemRoot.setAttribute("data-passage-result-id", item.id || "");
            itemRoot.setAttribute("data-passage-original-url", url || "");
            itemRoot.classList.toggle("cmp-contentaisearch__item--no-image", !image);
            if (url && this._isSafeUrl(url)) {
                itemRoot.setAttribute("href", url);
            } else {
                itemRoot.removeAttribute("href");
                if (itemRoot.tagName === "A") {
                    var article = document.createElement(itemRoot.classList.contains("cmp-contentaisearch__row") ? "div" : "article");
                    article.className = itemRoot.className;
                    while (itemRoot.firstChild) {
                        article.appendChild(itemRoot.firstChild);
                    }
                    itemRoot.parentNode.replaceChild(article, itemRoot);
                }
            }
        }
    };

    ContentAISearch.prototype._generateResultItems = function(results) {
        var self = this;
        var html = "";
        var template = this._getActiveItemTemplate();
        if (!template) {
            return html;
        }
        results.forEach(function(item) {
            var el = document.createElement("div");
            el.innerHTML = template.innerHTML;
            self._populateItemNode(el, item);
            html += el.innerHTML;
        });
        return html;
    };

    ContentAISearch.prototype._generateSourceItems = function(hits) {
        var self = this;
        var html = "";
        if (!this._elements.sourceTemplate) {
            return html;
        }
        hits.forEach(function(hit) {
            var url = resolveMetadataUrl(hit.metadata, hit.source);
            var label = self._resolveHitLabel(hit);
            var el = document.createElement("div");
            el.innerHTML = self._elements.sourceTemplate.innerHTML;
            var linkNode = el.querySelector(selectors.source.link);
            var textNode = el.querySelector(selectors.source.text);
            if (url && self._isSafeUrl(url) && linkNode) {
                linkNode.setAttribute("href", url);
                linkNode.textContent = label;
                toggleShow(linkNode, true);
                toggleShow(textNode, false);
            } else if (textNode) {
                textNode.textContent = label;
                toggleShow(textNode, true);
                toggleShow(linkNode, false);
            }
            html += el.innerHTML;
        });
        return html;
    };

    ContentAISearch.prototype._renderResults = function() {
        if (!this._allResults.length) {
            this._elements.results.innerHTML = "";
            toggleShow(this._elements.resultsSection, false);
            toggleShow(this._elements.loadMore, false);
            return;
        }

        // Extra deduplicated results fetched while topping up stay buffered until Load more.
        var visible = this._allResults.slice(0, this._visibleCount || this._allResults.length);
        this._elements.results.innerHTML = this._generateResultItems(visible);
        this._applyPassageRecords();
        this._elements.results.classList.remove("cmp-contentaisearch__results--refresh");
        void this._elements.results.offsetWidth;
        this._elements.results.classList.add("cmp-contentaisearch__results--refresh");

        toggleShow(this._elements.resultsSection, true);
        toggleShow(this._elements.loadMore, this._hasMore || visible.length < this._allResults.length);
        this._saveSearchHistory();
    };

    ContentAISearch.prototype._historyScope = function() {
        return JSON.stringify([this._resourcePath, this._element.getAttribute("data-cmp-content-source"),
            this._element.getAttribute("data-cmp-passage-enrichment-enabled")]);
    };

    ContentAISearch.prototype._saveSearchHistory = function() {
        if (!this._passageEnabled || !this._element.isConnected || !this._resourcePath) {
            return;
        }
        try {
            var ready = this._pendingResultsQuery === null;
            var snapshot = {
                version: 1,
                scope: this._queryScope || this._historyScope(),
                capturedAt: Date.now(),
                query: this._currentQuery,
                layout: this._resultsLayout,
                ready: ready,
                results: ready ? this._allResults : [],
                records: ready ? this._passageRecords : [],
                protectedRecords: ready ? this._passageProtected : {},
                hasMore: this._hasMore,
                cursors: this._sourceCursors,
                visibleCount: this._visibleCount,
                pageSize: this._pageSize,
                needsEnrichment: this._passagePending || this._resumePassages,
                enriched: this._passageSettled
            };
            // Entry-local state only: no URL query, storage API, service configuration or credentials.
            // Bound storage; a large entry retains only the query and is re-searched on cold return.
            if (snapshot.results.length > 100 || JSON.stringify(snapshot).length > 200000) {
                snapshot.results = [];
                snapshot.records = [];
                snapshot.protectedRecords = {};
                snapshot.cursors = {};
                snapshot.ready = false;
            }
            var current = history.state;
            var state = current && typeof current === "object" && !Array.isArray(current) ? Object.assign({}, current) : {};
            var entries = Object.assign({}, state.cmpPassageSearch || {});
            entries[this._resourcePath] = snapshot;
            state.cmpPassageSearch = entries;
            history.replaceState(state, "");
        } catch (e) {
            // Browser history can be unavailable or full; normal search must not depend on it.
        }
    };

    ContentAISearch.prototype._restoreSearchHistory = function() {
        var saved;
        try {
            saved = history.state && history.state.cmpPassageSearch && history.state.cmpPassageSearch[this._resourcePath];
            if (!saved || saved.version !== 1 || saved.scope !== this._historyScope() ||
                    typeof saved.query !== "string" || !saved.query || saved.query.length > 512 ||
                    !Number.isFinite(saved.capturedAt) || Date.now() - saved.capturedAt > 300000 ||
                    saved.capturedAt > Date.now() || !Array.isArray(saved.results) || saved.results.length > 100 ||
                    !Array.isArray(saved.records) || saved.records.length > 3 || JSON.stringify(saved).length > 200000) {
                return;
            }
            if (!saved.results.every(function(item) {
                return item && typeof item === "object" && typeof item.id === "string" && item.data && typeof item.data === "object";
            })) {
                return;
            }
        } catch (e) {
            return;
        }
        this._currentQuery = saved.query;
        this._queryScope = saved.scope;
        this._elements.input.value = saved.query;
        this._syncClearButton();
        this._resultsLayout = saved.layout === "list" ? "list" : "card";
        this._applyLayoutClass();
        this._syncLayoutButtons();
        // Results whose navigation links never finished processing are searched again rather than shown half-ready.
        if (!saved.ready || saved.enriched !== true) {
            this._runResultsSearch(saved.query);
            return;
        }
        this._allResults = saved.results;
        this._passageRecords = saved.records;
        this._passageProtected = saved.protectedRecords && typeof saved.protectedRecords === "object"
            ? saved.protectedRecords : Object.create(null);
        this._hasMore = saved.hasMore === true;
        this._sourceCursors = saved.cursors && typeof saved.cursors === "object" ? saved.cursors : {};
        this._pageSize = Number.isInteger(saved.pageSize) && saved.pageSize > 0 ? Math.min(saved.pageSize, 100) : 10;
        this._visibleCount = Number.isInteger(saved.visibleCount) && saved.visibleCount > 0
            ? Math.min(saved.visibleCount, saved.results.length) : saved.results.length;
        this._renderResults();
        if (saved.needsEnrichment) {
            this._enrichPassages(saved.query);
        }
    };

    ContentAISearch.prototype._detachPassageListeners = function() {
        window.removeEventListener("pagehide", this._pageHideListener);
        window.removeEventListener("pageshow", this._pageShowListener);
    };

    ContentAISearch.prototype._onPassagePageHide = function() {
        if (!this._element.isConnected) {
            this._detachPassageListeners();
            return;
        }
        this._resumePassages = this._passagePending;
        this._saveSearchHistory();
        if (this._passageController) {
            this._passageController.abort();
        }
        this._passagePending = false;
        this._passageGeneration++;
    };

    ContentAISearch.prototype._onPassagePageShow = function(event) {
        if (!this._element.isConnected) {
            this._detachPassageListeners();
            return;
        }
        if (!event.persisted) {
            return;
        }
        // BFCache retains accepted DOM links; do not rebuild them or rerun completed model calls.
        // Any in-flight pagination/search callbacks belong to the document we left.
        this._resultsRequestId++;
        if (this._elements.loadMore) {
            this._elements.loadMore.disabled = false;
        }
        if (this._pendingResultsQuery !== null) {
            this._pendingResultsQuery = null;
            this._runResultsSearch(this._currentQuery);
        } else if (this._resumePassages && this._currentQuery) {
            this._resumePassages = false;
            this._enrichPassages(this._currentQuery);
        }
    };

    ContentAISearch.prototype._enrichPassages = function(query) {
        if (!this._passageEnabled || typeof AbortController === "undefined") {
            return Promise.resolve();
        }
        var self = this;
        var selected = this._allResults.slice(0, Math.min(3, this._visibleCount || this._allResults.length));
        var ids = selected.map(function(item) {
            return item.id;
        }).filter(function(id) {
            return typeof id === "string" && id.length > 0 && id.length <= 256;
        });
        if (!ids.length) {
            return Promise.resolve();
        }
        var controller = new AbortController();
        var timer = setTimeout(function() {
            controller.abort();
        }, PASSAGE_CLIENT_TIMEOUT_MS);
        var generation = this._passageGeneration;
        this._passageController = controller;
        this._passagePending = true;
        this._resumePassages = false;
        this._saveSearchHistory();
        var source = this._element.getAttribute("data-cmp-content-source");
        var url = this._resourcePath + ".passages.json?q=" + encodeURIComponent(query) +
            "&resultIds=" + encodeURIComponent(JSON.stringify(ids));
        return fetch(url, { credentials: "same-origin", cache: "no-store", signal: controller.signal })
            .then(function(response) {
                if (!response.ok) {
                    throw new Error("Passage enrichment unavailable");
                }
                return response.json();
            })
            .then(function(data) {
                if (controller.signal.aborted || generation !== self._passageGeneration ||
                        query !== self._currentQuery || source !== self._element.getAttribute("data-cmp-content-source") ||
                        !self._element.isConnected) {
                    return;
                }
                self._passageRecords = (Array.isArray(data.results) ? data.results : []).slice(0, 3);
                self._passagePending = false;
                self._passageSettled = true;
                self._applyPassageRecords();
                self._saveSearchHistory();
            })
            .catch(function() {
                // Search and ordinary links remain usable; do not log fetched quotations or URLs.
                if (self._passageController === controller && generation === self._passageGeneration) {
                    self._passagePending = false;
                    self._saveSearchHistory();
                }
            })
            .then(function() {
                clearTimeout(timer);
            });
    };

    ContentAISearch.prototype._applyPassageRecords = function() {
        var self = this;
        if (!this._elements.results || !this._passageRecords.length) {
            return;
        }
        var cards = this._elements.results.querySelectorAll(selectors.item.self);
        this._passageRecords.forEach(function(record) {
            if (!record || typeof record.id !== "string" || typeof record.snippet !== "string" ||
                    Array.from(record.snippet).length > 400) {
                return;
            }
            for (var i = 0; i < cards.length; i++) {
                var card = cards[i];
                var protectionKey = JSON.stringify([card.getAttribute("data-passage-result-id"),
                    card.getAttribute("data-passage-original-url")]);
                if (record.id !== card.getAttribute("data-passage-result-id") ||
                        self._passageProtected[protectionKey] === true || card.hasAttribute("data-passage-interacted") ||
                        card.contains(document.activeElement)) {
                    continue;
                }
                // Interaction freezes the current navigation, not necessarily the original page URL.
                var accepted = self._passageProtected[protectionKey] || record;
                if (!accepted || accepted.id !== record.id || typeof accepted.snippet !== "string" ||
                        Array.from(accepted.snippet).length > 400 || typeof accepted.passageUrl !== "string" ||
                        accepted.passageUrl.length > 2048) {
                    continue;
                }
                try {
                    var original = new URL(card.getAttribute("data-passage-original-url"));
                    var returnedOriginal = new URL(accepted.originalUrl);
                    var target = new URL(accepted.passageUrl);
                    var fragment = target.hash;
                    original.hash = "";
                    returnedOriginal.hash = "";
                    target.hash = "";
                    if (original.protocol !== "https:" || original.username || original.password ||
                            original.href !== returnedOriginal.href || original.href !== target.href ||
                            fragment.indexOf("#:~:text=") !== 0) {
                        continue;
                    }
                    var description = card.querySelector(selectors.item.description);
                    if (!description || !self._isSafeUrl(accepted.passageUrl)) {
                        continue;
                    }
                    description.textContent = accepted.snippet;
                    description.removeAttribute("hidden");
                    card.setAttribute("href", accepted.passageUrl);
                    self._passageApplied[protectionKey] = accepted;
                    var parent = card.parentNode;
                    if (!parent.querySelector(".cmp-contentaisearch__original-source")) {
                        var alternative = document.createElement("a");
                        alternative.className = "cmp-contentaisearch__original-source";
                        alternative.href = original.href;
                        alternative.textContent = "Open original page";
                        parent.appendChild(alternative);
                    }
                } catch (e) {
                    // Missing or mismatched source identity leaves this card unchanged.
                }
            }
        });
    };

    ContentAISearch.prototype._renderSummary = function(data, requestId) {
        var fullText = data.result || "";
        var hits = data.hits || [];

        if (requestId !== this._genSearchRequestId) {
            return;
        }

        if (this._elements.sources) {
            this._elements.sources.innerHTML = this._generateSourceItems(hits);
        }
        this._elements.summaryText.innerHTML = this._renderMarkdownSummary(fullText);
        toggleShow(this._elements.summary, true);
    };

    function escapeHtml(str) {
        return String(str)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    // Matches either a markdown link "[label](url)" (groups 1-2) or, failing that, a bare "https://..."
    // URL (group 3) so plain-text URLs in the generative answer (e.g. "Page: https://...") render as
    // clickable links too, not just explicit markdown links.
    var MARKDOWN_LINK_OR_BARE_URL = /\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)|(https?:\/\/[^\s<]+)/g;

    // Trailing punctuation that normally belongs to the surrounding sentence, not the URL itself
    // (e.g. "https://example.com/page." at the end of a sentence).
    var URL_TRAILING_PUNCTUATION = /[).,;:!?]+$/;

    ContentAISearch.prototype._renderMarkdownInline = function(text) {
        var self = this;
        var html = escapeHtml(text);
        html = html.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
        html = html.replace(MARKDOWN_LINK_OR_BARE_URL, function(match, label, mdUrl, bareUrl) {
            if (mdUrl) {
                return self._isSafeUrl(mdUrl) ? '<a href="' + mdUrl + '">' + label + "</a>" : label;
            }
            var trailingMatch = bareUrl.match(URL_TRAILING_PUNCTUATION);
            var trailing = trailingMatch ? trailingMatch[0] : "";
            var url = trailing ? bareUrl.slice(0, -trailing.length) : bareUrl;
            return self._isSafeUrl(url) ? '<a href="' + url + '">' + url + "</a>" + trailing : match;
        });
        return html;
    };

    ContentAISearch.prototype._renderMarkdownSummary = function(text) {
        var lines = String(text || "").split(/\r?\n/);
        var html = "";
        var listOpen = false;
        var i;
        var trimmed;
        for (i = 0; i < lines.length; i++) {
            trimmed = lines[i].replace(/^\s+/, "");
            if (/^[-*]\s+/.test(trimmed)) {
                if (!listOpen) {
                    html += "<ul>";
                    listOpen = true;
                }
                html += "<li>" + this._renderMarkdownInline(trimmed.replace(/^[-*]\s+/, "")) + "</li>";
            } else {
                if (listOpen) {
                    html += "</ul>";
                    listOpen = false;
                }
                if (trimmed.length > 0) {
                    html += "<p>" + this._renderMarkdownInline(trimmed) + "</p>";
                }
            }
        }
        if (listOpen) {
            html += "</ul>";
        }
        return html;
    };

    function stripAsciiControlsAndWhitespaceForSchemeCheck(str) {
        var out = "";
        var i;
        var ch;
        var c;
        for (i = 0; i < str.length; i++) {
            ch = str.charAt(i);
            c = str.charCodeAt(i);
            if (c <= 31 || c === 127) {
                continue;
            }
            if (/\s/.test(ch)) {
                continue;
            }
            out += ch;
        }
        return out;
    }

    ContentAISearch.prototype._isSafeUrl = function(url) {
        if (!url) {
            return false;
        }
        var sanitized = stripAsciiControlsAndWhitespaceForSchemeCheck(String(url));
        if (/^https?:\/\//i.test(sanitized)) {
            return true;
        }
        return !/^[a-z][a-z0-9+.-]*:/i.test(sanitized);
    };

    function onDocumentReady() {
        var elements = document.querySelectorAll(selectors.self);
        for (var i = 0; i < elements.length; i++) {
            new ContentAISearch(elements[i]);
        }
    }

    if (document.readyState !== "loading") {
        onDocumentReady();
    } else {
        document.addEventListener("DOMContentLoaded", onDocumentReady);
    }
})();
