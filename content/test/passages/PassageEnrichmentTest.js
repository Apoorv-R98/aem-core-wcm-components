/*
 * Copyright 2026 Adobe. All rights reserved.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations under the License.
 */
describe("Content AI v2 passage enrichment", function() {
    var root, script, pending, fetchSpy, savedHistory;
    var count = 0;
    var oversizedResults = false;
    var ogImage = "";
    var sourcePath = "/base/src/content/jcr_root/apps/core/wcm/components/contentaisearch/v2/contentaisearch/clientlibs/site/js/contentaisearch.js";
    function item(id, url) {
        var result = {id: id, score: 1, data: {source: url, metadata: {title: "Returns", description: "Original description"}}};
        if (ogImage) { result.data.metadata.meta = {image: ogImage}; }
        if (oversizedResults) { result.data.text = 'x'.repeat(210000); }
        return result;
    }
    function tick() { return new Promise(function(resolve) { setTimeout(resolve, 0); }); }
    function until(predicate) {
        var attempts = 0;
        return new Promise(function(resolve, reject) {
            function check() {
                if (predicate()) { resolve(); }
                else if (++attempts > 100) { reject(new Error("Expected component behavior did not occur")); }
                else { setTimeout(check, 10); }
            }
            check();
        });
    }
    function submit(query) {
        root.querySelector("input").value = query;
        root.querySelector("form").dispatchEvent(new Event("submit", {bubbles: true, cancelable: true}));
    }
    beforeEach(function() { savedHistory = history.state; oversizedResults = false; ogImage = ""; history.replaceState(null, ""); });
    function setup(enabled, withMore, reuseFetch) {
        root = document.createElement("section");
        root.setAttribute("data-cmp-is", "contentaisearch");
        root.setAttribute("data-cmp-resource-path", "/content/poc");
        if (enabled) { root.setAttribute("data-cmp-passage-enrichment-enabled", enabled === "false" ? "false" : ""); }
        root.innerHTML = '<form data-cmp-hook-contentaisearch="form"><input data-cmp-hook-contentaisearch="input"></form>' +
            '<div data-cmp-hook-contentaisearch="resultsLoading" hidden></div>' +
            '<div data-cmp-hook-contentaisearch="resultsSection"><ul data-cmp-hook-contentaisearch="results"></ul>' +
            '<button data-cmp-hook-contentaisearch="layoutList">List</button><button data-cmp-hook-contentaisearch="layoutCard">Cards</button>' +
            '<button data-cmp-hook-contentaisearch="loadMore">More</button></div>' +
            '<template data-cmp-hook-contentaisearch="itemTemplateList"><li><a data-cmp-hook-contentaisearch="item">' +
            '<h3 data-cmp-hook-contentaisearch="itemTitle"></h3><p data-cmp-hook-contentaisearch="itemDescription"></p></a></li></template>' +
            '<template data-cmp-hook-contentaisearch="itemTemplateCard"><li><a data-cmp-hook-contentaisearch="item">' +
            '<img data-cmp-hook-contentaisearch="itemImage" hidden><span data-cmp-hook-contentaisearch="itemImagePlaceholder"></span>' +
            '<h3 data-cmp-hook-contentaisearch="itemTitle"></h3><p data-cmp-hook-contentaisearch="itemDescription"></p></a></li></template>';
        document.body.appendChild(root);
        if (!reuseFetch) {
        pending = [];
        var moreCalls = 0;
        fetchSpy = spyOn(window, "fetch").and.callFake(function(url, options) {
            if (url.indexOf(".passages.json") !== -1) {
                return new Promise(function(resolve) { pending.push({url: url, options: options, resolve: function(results) {
                    resolve({ok: true, json: function() { return Promise.resolve({results: results}); }});
                }, fail: function() { resolve({ok: false}); }}); });
            }
            if (url.indexOf("cursors=") !== -1) {
                var id = ++moreCalls === 1 ? "D" : "E";
                return Promise.resolve({ok: true, json: function() { return Promise.resolve({hasMore: moreCalls === 1,
                    sourceCursors: {source: "next"}, results: [item(id, "https://example.com/help?article=" + id)]}); }});
            }
            return Promise.resolve({ok: true, json: function() { return Promise.resolve({hasMore: !!withMore, sourceCursors: {source: "next"}, results: [
                item("A1", "https://example.com/help?article=a"), item("A2", "https://example.com/help?article=a"),
                item("B", "https://example.com/help?article=b"), item("C", "https://example.com/help?article=c")
            ]}); }});
        });
        }
        return new Promise(function(resolve, reject) {
            script = document.createElement("script"); script.src = sourcePath + "?case=" + (++count);
            script.onload = resolve; script.onerror = reject; document.body.appendChild(script);
        });
    }
    afterEach(function() { if (root) { root.remove(); } if (script) { script.remove(); } history.replaceState(savedHistory, ""); });

    it("requests three displayed IDs after dedup and renders source text safely", async function() {
        await setup(true); submit("returns");
        await until(function() { return pending.length === 1; });
        expect(JSON.parse(new URL(pending[0].url, location.href).searchParams.get("resultIds"))).toEqual(["A1", "B", "C"]);
        pending[0].resolve([{id: "B", originalUrl: "https://example.com/help?article=b",
            passageUrl: "https://example.com/help?article=b#:~:text=Return%20unused%20items.", snippet: "<img src=x onerror=bad()> Return unused items."}]);
        await until(function() { return !!root.querySelector('a[href*="#:~:text="]'); });
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(3);
        var card = root.querySelector('a[href*="#:~:text="]');
        expect(card.querySelector("p").textContent).toContain("<img src=x");
        expect(card.querySelector("p img")).toBeNull();
        expect(card.parentNode.querySelector(".cmp-contentaisearch__original-source").href).toBe("https://example.com/help?article=b");
    });
    it("shows a loader and no results until navigation links are ready, then reveals everything at once", async function() {
        await setup(true); submit("returns");
        await until(function() { return pending.length === 1; });
        var loader = root.querySelector('[data-cmp-hook-contentaisearch="resultsLoading"]');
        expect(loader.hidden).toBeFalse();
        expect(root.querySelector('[data-cmp-hook-contentaisearch="resultsSection"]').hidden).toBeTrue();
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(0);
        pending[0].resolve([enrichedRecord()]);
        await until(function() { return loader.hidden; });
        expect(root.querySelector('[data-cmp-hook-contentaisearch="resultsSection"]').hidden).toBeFalse();
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(3);
        expect(root.querySelectorAll('a[href*="#:~:text="]').length).toBe(1);
    });
    it("hides the loader and shows ordinary results when link processing fails", async function() {
        await setup(true); submit("returns");
        await until(function() { return pending.length === 1; });
        pending[0].fail();
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 3; });
        expect(root.querySelector('[data-cmp-hook-contentaisearch="resultsLoading"]').hidden).toBeTrue();
        expect(root.querySelector('a[href*="#:~:text="]')).toBeNull();
    });
    it("keeps the loader for the newest query when an older one is superseded", async function() {
        await setup(true); submit("first"); await until(function() { return pending.length === 1; });
        submit("second"); await until(function() { return pending.length === 2; });
        pending[0].resolve([enrichedRecord()]); await tick(); await tick();
        expect(root.querySelector('[data-cmp-hook-contentaisearch="resultsLoading"]').hidden).toBeFalse();
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(0);
        pending[1].resolve([enrichedRecord()]);
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 3; });
        expect(root.querySelector('[data-cmp-hook-contentaisearch="resultsLoading"]').hidden).toBeTrue();
    });
    it("shows the meta.image (og:image) from result metadata on cards and ignores unsafe image URLs", async function() {
        ogImage = "https://example.com/cover.jpg";
        await setup(false); submit("returns");
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 3; });
        var image = root.querySelector('[data-cmp-hook-contentaisearch="itemImage"]');
        expect(image.getAttribute("src")).toBe("https://example.com/cover.jpg");
        expect(image.hidden).toBeFalse();
        root.querySelector("input").value = "";
        ogImage = "javascript:bad()";
        submit("again");
        await until(function() { return root.querySelector('[data-cmp-hook-contentaisearch="itemImage"]').getAttribute("src") === null; });
    });
    it("does not show the loader when enrichment is disabled", async function() {
        await setup(false); submit("returns");
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 3; });
        expect(root.querySelector('[data-cmp-hook-contentaisearch="resultsLoading"]').hidden).toBeTrue();
    });
    it("does not request enrichment when disabled", async function() {
        await setup(false); submit("returns");
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 3; });
        expect(pending.length).toBe(0);
        expect(fetchSpy.calls.count()).toBe(1);
    });
    it("does not treat a string false author value as enabled", async function() {
        await setup("false"); submit("returns");
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 3; });
        expect(pending.length).toBe(0);
        expect(fetchSpy.calls.count()).toBe(1);
    });
    it("ignores a stale enrichment response after another query", async function() {
        await setup(true); submit("first"); await until(function() { return pending.length === 1; });
        submit("second"); await until(function() { return pending.length === 2; });
        expect(pending[0].options.signal.aborted).toBeTrue();
        pending[0].resolve([{id: "A1", originalUrl: "https://example.com/help?article=a",
            passageUrl: "https://example.com/help?article=a#:~:text=old", snippet: "Old query text"}]);
        await tick(); await tick();
        expect(root.textContent).not.toContain("Old query text");
    });
    it("rejects a returned link whose query-string identity does not match the card", async function() {
        await setup(true); submit("returns"); await until(function() { return pending.length === 1; });
        pending[0].resolve([
            {id: "B", originalUrl: "https://example.com/help?article=b", passageUrl: "https://example.com/help?article=wrong#:~:text=x", snippet: "Wrong article"}
        ]);
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 3; });
        expect(root.textContent).not.toContain("Wrong article");
        expect(root.querySelector('a[href*="#:~:text="]')).toBeNull();
    });
    function enrichedRecord() {
        return {id: "A1", originalUrl: "https://example.com/help?article=a",
            passageUrl: "https://example.com/help?article=a#:~:text=Return%20unused%20items.", snippet: "Return unused items."};
    }
    async function enrichFirst(withMore) {
        await setup(true, withMore); submit("returns"); await until(function() { return pending.length === 1; });
        pending[0].resolve([enrichedRecord()]);
        await until(function() { return !!root.querySelector('a[href*="#:~:text="]'); });
    }
    it("keeps an already enriched clicked link through Back and layout changes", async function() {
        await enrichFirst(false);
        root.querySelector('[data-cmp-hook-contentaisearch="item"]').dispatchEvent(new Event("pointerdown", {bubbles: true}));
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: true}));
        window.dispatchEvent(new PageTransitionEvent("pageshow", {persisted: true}));
        root.querySelector('[data-cmp-hook-contentaisearch="layoutList"]').click();
        expect(root.querySelector('[data-cmp-hook-contentaisearch="item"]').href).toBe(enrichedRecord().passageUrl);
        root.querySelector('[data-cmp-hook-contentaisearch="layoutCard"]').click();
        expect(root.querySelectorAll('.cmp-contentaisearch__original-source').length).toBe(1);
        expect(pending.length).toBe(1);
    });
    it("keeps an already enriched clicked link through Back and Load more", async function() {
        await enrichFirst(true);
        root.querySelector('[data-cmp-hook-contentaisearch="item"]').dispatchEvent(new Event("pointerdown", {bubbles: true}));
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: true}));
        window.dispatchEvent(new PageTransitionEvent("pageshow", {persisted: true}));
        root.querySelector('[data-cmp-hook-contentaisearch="loadMore"]').click();
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 5; });
        expect(root.querySelector('[data-cmp-hook-contentaisearch="item"]').href).toBe(enrichedRecord().passageUrl);
        expect(pending.length).toBe(1);
    });
    it("does not discard in-flight enrichment when Load more advances the result request ID", async function() {
        await setup(true, true); submit("returns"); await until(function() { return pending.length === 1; });
        root.querySelector('[data-cmp-hook-contentaisearch="loadMore"]').click();
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 5; });
        pending[0].resolve([enrichedRecord()]); await tick(); await tick();
        expect(root.querySelector('[data-cmp-hook-contentaisearch="item"]').href).toBe(enrichedRecord().passageUrl);
    });
    it("restores a cold history entry without rerunning search or Azure", async function() {
        await enrichFirst(false);
        root.querySelector('[data-cmp-hook-contentaisearch="layoutList"]').click();
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: false}));
        root.remove(); script.remove(); const calls = fetchSpy.calls.count();
        await setup(true, false, true); await tick();
        expect(root.querySelector('input').value).toBe("returns");
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(3);
        expect(root.querySelector('a[href*="#:~:text="]')).not.toBeNull();
        expect(root.classList.contains('cmp-contentaisearch--list')).toBeTrue();
        expect(fetchSpy.calls.count()).toBe(calls);
    });
    it("can resubmit the same query after history restoration", async function() {
        await enrichFirst(false);
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: false}));
        root.remove(); script.remove();
        await setup(true, false, true); submit("returns");
        await until(function() { return pending.length === 2; });
        pending[1].resolve([enrichedRecord()]); await tick(); await tick();
        expect(root.querySelector('a[href*="#:~:text="]')).not.toBeNull();
    });
    it("resumes cancelled in-flight enrichment once after BFCache return", async function() {
        await setup(true); submit("returns"); await until(function() { return pending.length === 1; });
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: true}));
        expect(pending[0].options.signal.aborted).toBeTrue();
        window.dispatchEvent(new PageTransitionEvent("pageshow", {persisted: true}));
        await tick();
        expect(pending.length).toBe(2);
        pending[0].resolve([{...enrichedRecord(), snippet: "Stale pre-navigation response"}]);
        pending[1].resolve([enrichedRecord()]); await tick(); await tick();
        expect(root.textContent).not.toContain('Stale pre-navigation response');
        expect(root.querySelector('a[href*="#:~:text="]')).not.toBeNull();
    });
    it("restores loaded result count and cursor without another enrichment request", async function() {
        await enrichFirst(true);
        root.querySelector('[data-cmp-hook-contentaisearch="loadMore"]').click();
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 5; });
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: false}));
        root.remove(); script.remove(); const calls = fetchSpy.calls.count();
        await setup(true, false, true); await tick();
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(5);
        expect(root.querySelectorAll('a[href*="#:~:text="]').length).toBe(1);
        expect(fetchSpy.calls.count()).toBe(calls);
        expect(pending.length).toBe(1);
    });
    it("does not recover results from an expired history snapshot", async function() {
        await enrichFirst(false);
        const state = history.state;
        state.cmpPassageSearch['/content/poc'].capturedAt = Date.now() - 300001;
        history.replaceState(state, ""); root.remove(); script.remove();
        await setup(true, false, true); await tick();
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(0);
        expect(pending.length).toBe(1);
    });
    it("does not restore results under a different configured source", async function() {
        await enrichFirst(false);
        const state = history.state;
        state.cmpPassageSearch['/content/poc'].scope = JSON.stringify(['/content/poc', 'other-source', '']);
        history.replaceState(state, ""); root.remove(); script.remove();
        await setup(true, false, true); await tick();
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(0);
        expect(pending.length).toBe(1);
    });
    it("preserves unrelated application history state and clears search recovery on clear", async function() {
        history.replaceState({otherWidget: {selected: 'retained'}}, "");
        await enrichFirst(false);
        expect(history.state.otherWidget.selected).toBe('retained');
        root.querySelector('input').value = '';
        root.querySelector('input').dispatchEvent(new Event('input'));
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: false}));
        root.remove(); script.remove();
        await setup(true, false, true); await tick();
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(0);
        expect(root.querySelector('input').value).toBe('');
        expect(history.state.otherWidget.selected).toBe('retained');
    });
    it("saves history once per card interaction, not on every key or pointer event", async function() {
        await enrichFirst(false);
        const card = root.querySelector('[data-cmp-hook-contentaisearch="item"]');
        const replace = spyOn(history, "replaceState").and.callThrough();
        ["pointerdown", "focusin", "keydown", "keydown", "keydown"].forEach(function(name) {
            card.dispatchEvent(new Event(name, {bubbles: true}));
        });
        expect(replace.calls.count()).toBe(1);
    });
    it("removes window lifecycle listeners once the component is detached", async function() {
        await setup(true);
        const remove = spyOn(window, "removeEventListener").and.callThrough();
        root.remove();
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: true}));
        const names = remove.calls.allArgs().map(function(a) { return a[0]; });
        expect(names).toContain("pagehide");
        expect(names).toContain("pageshow");
    });
    it("does not restore results cold when their navigation links never finished processing", async function() {
        await setup(true); submit("returns"); await until(function() { return pending.length === 1; });
        pending[0].fail();
        await until(function() { return root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length === 3; });
        window.dispatchEvent(new PageTransitionEvent("pagehide", {persisted: false}));
        root.remove(); script.remove();
        await setup(true, false, true);
        await until(function() { return pending.length === 2; });
        expect(root.querySelector('input').value).toBe("returns");
        expect(root.querySelector('[data-cmp-hook-contentaisearch="resultsLoading"]').hidden).toBeFalse();
        expect(root.querySelectorAll('[data-cmp-hook-contentaisearch="item"]').length).toBe(0);
        pending[1].resolve([enrichedRecord()]);
        await until(function() { return !!root.querySelector('a[href*="#:~:text="]'); });
    });
    it("restarts an interrupted initial search once and ignores its old response after Back", async function() {
        await setup(true);
        var resolveOldSearch, searchCount = 0;
        fetchSpy.and.callFake(function(url, options) {
            if (url.includes('.passages.json')) {
                return new Promise(function(resolve) { pending.push({url: url, options: options,
                    resolve: function(results) { resolve({ok: true, json: function() { return Promise.resolve({results: results}); }}); }}); });
            }
            searchCount++;
            if (searchCount === 1) { return new Promise(function(resolve) { resolveOldSearch = resolve; }); }
            return Promise.resolve({ok: true, json: function() { return Promise.resolve({hasMore: false,
                results: [item('A1', 'https://example.com/help?article=a')]}); }});
        });
        submit('returns');
        window.dispatchEvent(new PageTransitionEvent('pagehide', {persisted: true}));
        window.dispatchEvent(new PageTransitionEvent('pageshow', {persisted: true}));
        await until(function() { return pending.length === 1; });
        resolveOldSearch({ok: true, json: function() { return Promise.resolve({hasMore: false,
            results: [item('stale', 'https://example.com/help?article=stale')]}); }});
        pending[0].resolve([enrichedRecord()]); await tick(); await tick();
        expect(searchCount).toBe(2);
        expect(pending.length).toBe(1);
        expect(root.querySelector('[data-passage-result-id="stale"]')).toBeNull();
        expect(root.querySelector('a[href*="#:~:text="]')).not.toBeNull();
    });
    it("cold-restores an oversized snapshot by re-searching exactly once", async function() {
        oversizedResults = true;
        await enrichFirst(false);
        window.dispatchEvent(new PageTransitionEvent('pagehide', {persisted: false}));
        expect(history.state.cmpPassageSearch['/content/poc'].ready).toBeFalse();
        expect(history.state.cmpPassageSearch['/content/poc'].results.length).toBe(0);
        root.remove(); script.remove(); const calls = fetchSpy.calls.count();
        oversizedResults = false;
        await setup(true, false, true);
        await until(function() { return pending.length === 2; });
        expect(root.querySelector('input').value).toBe('returns');
        expect(fetchSpy.calls.count()).toBe(calls + 2);
        pending[1].resolve([enrichedRecord()]); await tick(); await tick();
        expect(root.querySelector('a[href*="#:~:text="]')).not.toBeNull();
    });
});
