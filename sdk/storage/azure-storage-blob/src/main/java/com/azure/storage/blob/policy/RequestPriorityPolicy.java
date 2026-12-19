// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.blob.policy;

import com.azure.core.http.HttpHeaderName;
import com.azure.core.http.HttpPipelineCallContext;
import com.azure.core.http.HttpPipelineNextPolicy;
import com.azure.core.http.HttpPipelineNextSyncPolicy;
import com.azure.core.http.HttpResponse;
import com.azure.core.http.policy.HttpPipelinePolicy;
import reactor.core.publisher.Mono;

/**
 * Internal policy for the default Storage request priority.
 *
 * <p>Reserved for internal use.</p>
 */
public final class RequestPriorityPolicy implements HttpPipelinePolicy {
    private static final HttpHeaderName REQUEST_PRIORITY = HttpHeaderName.fromString("x-ms-request-priority");
    /** Context key used to propagate the request priority internally. */
    public static final String REQUEST_PRIORITY_CONTEXT_KEY = "azure-storage-default-request-priority";
    private final Integer priority;

    /**
     * Creates the request priority policy.
     *
     * @param priority The request priority.
     */
    public RequestPriorityPolicy(Integer priority) {
        this.priority = priority;
    }

    @Override
    public Mono<HttpResponse> process(HttpPipelineCallContext context, HttpPipelineNextPolicy next) {
        setPriority(context);
        return next.process();
    }

    @Override
    public HttpResponse processSync(HttpPipelineCallContext context, HttpPipelineNextSyncPolicy next) {
        setPriority(context);
        return next.processSync();
    }

    private void setPriority(HttpPipelineCallContext context) {
        Object inherited = context.getData(REQUEST_PRIORITY_CONTEXT_KEY).orElse(priority);
        Integer value = inherited instanceof Integer ? (Integer) inherited : priority;
        context.setData(REQUEST_PRIORITY_CONTEXT_KEY, value);
        context.getHttpRequest().setHeader(REQUEST_PRIORITY, value.toString());
    }

}
