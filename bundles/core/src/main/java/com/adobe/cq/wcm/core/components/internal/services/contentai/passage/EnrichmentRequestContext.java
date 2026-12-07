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
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.function.LongSupplier;
import org.apache.http.client.methods.HttpRequestBase;

/** One monotonic deadline; cancelling closes active network operations. */
public final class EnrichmentRequestContext {
    private final LongSupplier clock;
    private final long start;
    private final long budget;
    private final Set<HttpRequestBase> requests = new HashSet<>();
    private boolean cancelled;
    public enum Stage { STARTED, RETRIEVAL, SOURCE_FETCH, EXTRACTION, MODEL_SELECTION, LINK_VALIDATION, COMPLETE }
    private volatile Stage stage = Stage.STARTED;
    public void stage(Stage stage) { this.stage = java.util.Objects.requireNonNull(stage); }
    public String stage() { return stage.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'); }

    public static EnrichmentRequestContext start(Duration budget) {
        return new EnrichmentRequestContext(budget, System::nanoTime);
    }
    EnrichmentRequestContext(Duration duration, LongSupplier clock) {
        this.clock = clock;
        this.start = clock.getAsLong();
        this.budget = duration.toNanos();
    }
    public synchronized long remainingMillis() {
        return cancelled ? 0 : Math.max(0, (budget - (clock.getAsLong() - start)) / 1_000_000);
    }
    public synchronized void checkActive() throws IOException {
        if (remainingMillis() == 0 || Thread.currentThread().isInterrupted()) {
            cancel();
            throw new IOException("Passage work expired");
        }
    }
    public synchronized void register(HttpRequestBase request) throws IOException {
        requests.add(request);
        checkActive();
    }
    public synchronized void unregister(HttpRequestBase request) { requests.remove(request); }
    public synchronized void cancel() {
        cancelled = true;
        for (HttpRequestBase request : requests) { request.abort(); }
        requests.clear();
    }
    public int timeout(int ceiling) throws IOException {
        checkActive();
        return (int) Math.min(ceiling, Math.max(1, remainingMillis()));
    }
}
