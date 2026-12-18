// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.blob;

import com.azure.core.test.http.MockHttpResponse;
import com.azure.core.test.http.NoOpHttpClient;
import com.azure.core.http.HttpClient;
import com.azure.core.http.HttpHeaderName;
import com.azure.core.http.HttpRequest;
import com.azure.core.http.HttpResponse;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import reactor.core.publisher.Mono;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class BlobServiceClientBuilderTests {

    @Test
    public void createBlobServiceClientWithEndpoint() {
        BlobServiceClient client = new BlobServiceClientBuilder().endpoint("https://127.0.0.1:10000")
            .httpClient(new NoOpHttpClient())
            .buildClient();

        assertEquals(client.getAccountUrl(), "https://127.0.0.1:10000/");
    }

    @Test
    public void createBlobServiceClientWithConnectionString() {
        BlobServiceClient client = new BlobServiceClientBuilder().connectionString(
            "DefaultEndpointsProtocol=https;AccountName=test;AccountKey=test;EndpointSuffix=ignored;BlobEndpoint=https://127.0.0.1:10000")
            .httpClient(new NoOpHttpClient())
            .buildClient();

        assertEquals(client.getAccountUrl(), "https://127.0.0.1:10000/");
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 3, 7, -1, 8 })
    public void blobClientSendsDefaultRequestPrioritySync(int priority) {
        CapturingHttpClient httpClient = new CapturingHttpClient();
        BlobClient client = new BlobClientBuilder().endpoint("https://account.blob.core.windows.net/container/blob")
            .defaultRequestPriority(priority)
            .httpClient(httpClient)
            .buildClient();

        client.getProperties();

        assertEquals(String.valueOf(priority), httpClient.lastPriority);
    }

    @Test
    public void blobAsyncClientSendsDefaultRequestPriorityAndUnsetOmitsHeader() {
        CapturingHttpClient priorityClient = new CapturingHttpClient();
        BlobAsyncClient priorityBlob
            = new BlobClientBuilder().endpoint("https://account.blob.core.windows.net/container/blob")
                .defaultRequestPriority(7)
                .httpClient(priorityClient)
                .buildAsyncClient();
        priorityBlob.getProperties().block();
        assertEquals("7", priorityClient.lastPriority);

        CapturingHttpClient unsetClient = new CapturingHttpClient();
        BlobAsyncClient unsetBlob
            = new BlobClientBuilder().endpoint("https://account.blob.core.windows.net/container/blob")
                .httpClient(unsetClient)
                .buildAsyncClient();
        unsetBlob.getProperties().block();
        assertEquals(null, unsetClient.lastPriority);
    }

    private static final class CapturingHttpClient implements HttpClient {
        private volatile String lastPriority;

        @Override
        public Mono<HttpResponse> send(HttpRequest request) {
            lastPriority = request.getHeaders().getValue(HttpHeaderName.fromString("x-ms-request-priority"));
            return Mono.just(new MockHttpResponse(request, 200));
        }
    }
}
