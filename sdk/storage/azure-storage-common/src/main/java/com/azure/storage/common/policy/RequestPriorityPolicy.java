// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.common.policy;

import com.azure.core.http.HttpHeaderName;
import com.azure.core.http.HttpPipelineCallContext;
import com.azure.core.http.HttpPipelineNextPolicy;
import com.azure.core.http.HttpPipelineNextSyncPolicy;
import com.azure.core.http.HttpResponse;
import com.azure.core.http.policy.HttpPipelinePolicy;
import reactor.core.publisher.Mono;

public final class RequestPriorityPolicy implements HttpPipelinePolicy {
    private static final HttpHeaderName REQUEST_PRIORITY = HttpHeaderName.fromString("x-ms-request-priority");
    private final Integer defaultRequestPriority;

    public RequestPriorityPolicy(Integer defaultRequestPriority) {
        this.defaultRequestPriority = defaultRequestPriority;
    }

    @Override
    public HttpResponse processSync(HttpPipelineCallContext context, HttpPipelineNextSyncPolicy next) {
        if (defaultRequestPriority != null)
            context.getHttpRequest().setHeader(REQUEST_PRIORITY, defaultRequestPriority.toString());
        return next.processSync();
    }

    @Override
    public Mono<HttpResponse> process(HttpPipelineCallContext context, HttpPipelineNextPolicy next) {
        if (defaultRequestPriority != null)
            context.getHttpRequest().setHeader(REQUEST_PRIORITY, defaultRequestPriority.toString());
        return next.process();
    }
}
