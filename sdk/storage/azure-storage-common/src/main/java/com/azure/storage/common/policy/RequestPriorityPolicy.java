// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.common.policy;

import com.azure.core.http.HttpPipelineCallContext;
import com.azure.core.http.HttpPipelineNextPolicy;
import com.azure.core.http.HttpPipelineNextSyncPolicy;
import com.azure.core.http.HttpPipelinePosition;
import com.azure.core.http.HttpResponse;
import com.azure.core.http.policy.HttpPipelinePolicy;
import com.azure.storage.common.implementation.Constants;
import reactor.core.publisher.Mono;

/** Adds the default request priority header to Blob and Data Lake requests. */
public final class RequestPriorityPolicy implements HttpPipelinePolicy {
    private final Integer requestPriority;

    /**
     * Creates a request priority policy.
     * @param requestPriority The default priority; null omits the header.
     */
    public RequestPriorityPolicy(Integer requestPriority) {
        this.requestPriority = requestPriority;
    }

    @Override
    public Mono<HttpResponse> process(HttpPipelineCallContext context, HttpPipelineNextPolicy next) {
        addHeader(context);
        return next.process();
    }

    @Override
    public HttpResponse processSync(HttpPipelineCallContext context, HttpPipelineNextSyncPolicy next) {
        addHeader(context);
        return next.processSync();
    }

    private void addHeader(HttpPipelineCallContext context) {
        if (requestPriority != null) {
            context.getHttpRequest()
                .setHeader(Constants.HeaderConstants.REQUEST_PRIORITY_HEADER_NAME, requestPriority.toString());
        }
    }

    @Override
    public HttpPipelinePosition getPipelinePosition() {
        return HttpPipelinePosition.PER_CALL;
    }
}
