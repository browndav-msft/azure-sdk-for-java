// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.blob.policy;

import com.azure.core.http.HttpPipelineCallContext;
import com.azure.core.http.HttpPipelineNextPolicy;
import com.azure.core.http.HttpPipelineNextSyncPolicy;
import com.azure.core.http.HttpPipelinePosition;
import com.azure.core.http.HttpResponse;
import com.azure.core.http.policy.HttpPipelinePolicy;
import reactor.core.publisher.Mono;

/** Internal wrapper that preserves an existing instrumentation policy's configuration. */
public final class PreservedInstrumentationPolicy implements HttpPipelinePolicy {
    private final HttpPipelinePolicy delegate;

    /**
     * Wraps an existing policy without reinitializing it.
     *
     * @param delegate The existing instrumentation policy.
     */
    public PreservedInstrumentationPolicy(HttpPipelinePolicy delegate) {
        this.delegate = delegate;
    }

    @Override
    public Mono<HttpResponse> process(HttpPipelineCallContext context, HttpPipelineNextPolicy next) {
        return delegate.process(context, next);
    }

    @Override
    public HttpResponse processSync(HttpPipelineCallContext context, HttpPipelineNextSyncPolicy next) {
        return delegate.processSync(context, next);
    }

    @Override
    public HttpPipelinePosition getPipelinePosition() {
        return delegate.getPipelinePosition();
    }
}
