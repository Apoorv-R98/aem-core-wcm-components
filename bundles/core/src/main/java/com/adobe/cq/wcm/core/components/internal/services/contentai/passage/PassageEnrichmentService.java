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
package com.adobe.cq.wcm.core.components.internal.services.contentai.passage;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.metatype.annotations.Designate;
import com.adobe.cq.wcm.core.components.services.contentai.ContentSourceSearchResult;

@Component(service = PassageEnrichmentService.class)
@Designate(ocd = PassageConfig.class)
public class PassageEnrichmentService implements AutoCloseable {
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS,
        new SynchronousQueue<>(), runnable -> { Thread thread = new Thread(runnable, "garage-week-passages"); thread.setDaemon(true); return thread; });
    private final Set<EnrichmentRequestContext> active = ConcurrentHashMap.newKeySet();
    private volatile State state = new State(Collections.emptySet(), Collections.emptySet(), new PublicPageFetcher(), null);

    @Activate @Modified
    protected synchronized void activate(PassageConfig config) {
        cancelActive();
        state = new State(Collections.emptySet(), Collections.emptySet(), new PublicPageFetcher(), null);
        if (!config.enabled()) { return; }
        try {
            Set<URI> origins = new HashSet<>();
            for (String origin : config.sourceOrigins()) { origins.add(URI.create(origin)); }
            configureTransport(origins, new HashSet<>(Arrays.asList(config.contentSources())), new PublicPageFetcher(),
                new AzurePassageSelector(AzureSettings.load(Paths.get(config.credentialFile()))));
        } catch (IOException | IllegalArgumentException e) {
            // Invalid or missing secret settings leave the POC disabled, without disclosing their values.
        }
    }
    synchronized void configureTransport(Set<URI> origins, Set<String> sources, PublicPageFetcher fetcher, AzurePassageSelector selector) {
        cancelActive();
        state = new State(origins, sources, fetcher, selector);
    }
    public boolean isEnabled() { return state.selector != null && !workers.isShutdown(); }
    public boolean approvesSources(List<String> sources) { return !sources.isEmpty() && state.sources.containsAll(sources); }

    public List<PassageEnrichment> execute(EnrichmentRequestContext context, Callable<List<PassageEnrichment>> work) {
        Future<List<PassageEnrichment>> future = null;
        try {
            synchronized (this) {
                if (!isEnabled() || context.remainingMillis() == 0) { return Collections.emptyList(); }
                active.add(context);
                future = workers.submit(() -> { context.checkActive(); return work.call(); });
            }
            return future.get(Math.max(1, context.remainingMillis()), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Collections.emptyList();
        } catch (ExecutionException | TimeoutException | RejectedExecutionException e) {
            return Collections.emptyList();
        } finally {
            context.cancel();
            if (future != null && !future.isDone()) { future.cancel(true); }
            active.remove(context);
        }
    }

    public List<PassageEnrichment> enrich(String query, List<ContentSourceSearchResult.Item> items, EnrichmentRequestContext context) {
        State current = state;
        List<PassageEnrichment> results = new ArrayList<>();
        if (current.selector == null) { return results; }
        for (ContentSourceSearchResult.Item item : items.subList(0, Math.min(3, items.size()))) {
            try {
                context.checkActive();
                context.stage(EnrichmentRequestContext.Stage.SOURCE_FETCH);
                URI source = sourceUrl(item);
                String html = current.fetcher.fetch(source, current.origins, context);
                context.stage(EnrichmentRequestContext.Stage.EXTRACTION);
                CapturedPage page = new PassageExtractor().capture(html);
                context.checkActive();
                context.stage(EnrichmentRequestContext.Stage.MODEL_SELECTION);
                Optional<String> chosen = current.selector.select(query, page.candidates, context);
                if (!chosen.isPresent()) { continue; }
                for (PassageCandidate candidate : page.candidates) {
                    if (!candidate.id.equals(chosen.get())) { continue; }
                    context.stage(EnrichmentRequestContext.Stage.LINK_VALIDATION);
                    Optional<URI> target = new TextFragmentLinkBuilder().build(source, candidate, page);
                    if (target.isPresent()) { results.add(new PassageEnrichment(item.getId(), source.toString(), target.get().toString(), candidate.excerpt)); }
                    break;
                }
            } catch (IOException | IllegalArgumentException e) {
                // Failed page/selection stays unchanged. No content/URL/credential exception logging.
            }
        }
        if (!results.isEmpty()) { context.stage(EnrichmentRequestContext.Stage.COMPLETE); }
        return results;
    }
    public static URI sourceUrl(ContentSourceSearchResult.Item item) throws IOException {
        Map<String, Object> data = item.getData();
        if (data == null) { throw new IOException("Missing source"); }
        Object metadata = data.get("metadata");
        Map<?, ?> fields = metadata instanceof Map ? (Map<?, ?>) metadata : Collections.emptyMap();
        for (Object value : new Object[]{fields.get("url"), fields.get("source"), data.get("source")}) {
            if (value instanceof String && !((String) value).isEmpty()) { return URI.create((String) value); }
        }
        throw new IOException("Missing source");
    }
    private void cancelActive() { for (EnrichmentRequestContext context : active) { context.cancel(); } }
    @Deactivate @Override public synchronized void close() { cancelActive(); workers.shutdownNow(); }

    private static final class State {
        private final Set<URI> origins;
        private final Set<String> sources;
        private final PublicPageFetcher fetcher;
        private final AzurePassageSelector selector;
        State(Set<URI> origins, Set<String> sources, PublicPageFetcher fetcher, AzurePassageSelector selector) {
            this.origins = Collections.unmodifiableSet(new HashSet<>(origins));
            this.sources = Collections.unmodifiableSet(new HashSet<>(sources));
            this.fetcher = fetcher;
            this.selector = selector;
        }
    }
}
