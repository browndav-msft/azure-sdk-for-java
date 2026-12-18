// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.common.implementation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class SasImplUtilsTests {

    private Map<String, String> requestHeaders;
    private Map<String, String> requestQueryParams;

    @BeforeEach
    public void setup() {
        requestHeaders = new HashMap<>();
        requestQueryParams = new HashMap<>();
    }

    @Test
    public void formatRequestHeadersNullReturnsNull() {
        assertNull(SasImplUtils.formatRequestHeaders(null, false));
    }

    @Test
    public void formatRequestHeadersEmptyReturnsNull() {
        assertNull(SasImplUtils.formatRequestHeaders(requestHeaders, false));
    }

    @Test
    public void formatRequestHeadersReturnsWithLastCharAsNewline() {
        requestHeaders.put("Some-Header", "someValue");
        String headerString = SasImplUtils.formatRequestHeaders(requestHeaders, true);

        assertNotEquals("", headerString);
        assertEquals("\n", headerString.substring(headerString.length() - 1));
    }

    @Test
    public void formatRequestHeadersForStringToSign() {
        requestHeaders.put(Constants.HeaderConstants.ENCRYPTION_KEY, "encryptionKeyValue");
        requestHeaders.put(Constants.HeaderConstants.CONTENT_ENCODING, "contentEncodingValue");
        requestHeaders.put(Constants.HeaderConstants.CONTENT_TYPE, "contentTypeValue");
        requestHeaders.put(Constants.HeaderConstants.CLIENT_REQUEST_ID, "clientRequestId");

        String expected
            = String.join("\n", "x-ms-encryption-key:encryptionKeyValue", "Content-Encoding:contentEncodingValue",
                "Content-Type:contentTypeValue", "x-ms-client-request-id:clientRequestId");

        String headers = SasImplUtils.formatRequestHeaders(requestHeaders, true);
        Integer newLineCount
            = Arrays.stream(headers.split("")).filter(s -> s.equals("\n")).collect(Collectors.toList()).size();

        String sortedExpected = Arrays.stream(expected.split("\n")).sorted().collect(Collectors.joining("\n")) + "\n";

        String sortedHeaders = Arrays.stream(headers.split("\n")).sorted().collect(Collectors.joining("\n")) + "\n";

        assertEquals(4, newLineCount);
        assertEquals(sortedExpected, sortedHeaders);
    }

    @Test
    public void formatRequestHeaders() {
        requestHeaders.put(Constants.HeaderConstants.ENCRYPTION_KEY, "encryptionKeyValue");
        requestHeaders.put(Constants.HeaderConstants.CONTENT_ENCODING, "contentEncodingValue");
        requestHeaders.put(Constants.HeaderConstants.CONTENT_TYPE, "contentTypeValue");
        requestHeaders.put(Constants.HeaderConstants.CLIENT_REQUEST_ID, "clientRequestId");

        String expected
            = String.join(",", "x-ms-encryption-key", "Content-Encoding", "Content-Type", "x-ms-client-request-id");

        String headers = SasImplUtils.formatRequestHeaders(requestHeaders, false);
        Integer expectedCount
            = Arrays.stream(headers.split("")).filter(s -> s.equals(",")).collect(Collectors.toList()).size() + 1;

        String sortedExpected = Arrays.stream(expected.split(",")).sorted().collect(Collectors.joining(","));
        String sortedHeaders = Arrays.stream(headers.split(",")).sorted().collect(Collectors.joining(","));

        assertEquals(4, expectedCount);
        assertEquals(sortedExpected, sortedHeaders);
    }

    @Test
    public void formatRequestQueryParamsNullReturnsNull() {
        assertNull(SasImplUtils.formatRequestQueryParameters(null, false));
    }

    @Test
    public void formatRequestQueryParamsEmptyReturnsNull() {
        assertNull(SasImplUtils.formatRequestQueryParameters(requestQueryParams, false));
    }

    @Test
    public void formatRequestQueryParamsReturnsWithFirstCharAsNewline() {
        requestQueryParams.put("someParam", "someValue");

        String queryParamString = SasImplUtils.formatRequestQueryParameters(requestQueryParams, true);

        assertNotEquals("", queryParamString);
        assertEquals("\n", queryParamString.substring(0, 1));
    }

    @Test
    public void formatRequestQueryParamsForStringToSign() {
        requestQueryParams.put("paramA", "valueA");
        requestQueryParams.put("paramB", "valueB");
        requestQueryParams.put("paramC", "valueC");
        String expected = "\nparamA:valueA\nparamB:valueB\nparamC:valueC";

        String queryParams = SasImplUtils.formatRequestQueryParameters(requestQueryParams, true);
        Integer newLineCount
            = Arrays.stream(queryParams.split("")).filter(s -> s.equals("\n")).collect(Collectors.toList()).size();
        String sortedExpected
            = "\n" + Arrays.stream(expected.substring(1).split("\n")).sorted().collect(Collectors.joining("\n"));
        String sortedQueryParams
            = "\n" + Arrays.stream(queryParams.substring(1).split("\n")).sorted().collect(Collectors.joining("\n"));

        assertEquals(3, newLineCount);
        assertEquals(sortedExpected, sortedQueryParams);
    }

    @Test
    public void formatRequestQueryParams() {
        requestQueryParams.put("paramA", "valueA");
        requestQueryParams.put("paramB", "valueB");
        requestQueryParams.put("paramC", "valueC");
        String expected = "paramA,paramB,paramC";

        String queryParams = SasImplUtils.formatRequestQueryParameters(requestQueryParams, false);
        Integer expectedCount
            = Arrays.stream(queryParams.split("")).filter(s -> s.equals(",")).collect(Collectors.toList()).size() + 1;
        String sortedExpected = Arrays.stream(expected.split(",")).sorted().collect(Collectors.joining(","));
        String sortedHeaders = Arrays.stream(queryParams.split(",")).sorted().collect(Collectors.joining(","));

        assertEquals(3, expectedCount);
        assertEquals(sortedExpected, sortedHeaders);
    }

    @ParameterizedTest
    @ValueSource(strings = { "a\nb", "a\r\nb", "\n", "trailing\n", "\r\nleading" })
    public void validateNoNewLineThrowsAndDoesNotEchoValue(String value) {
        IllegalArgumentException e
            = assertThrows(IllegalArgumentException.class, () -> SasImplUtils.validateNoNewLine(value, "SomeField"));

        assertTrue(e.getMessage().contains("SomeField"));
        assertFalse(e.getMessage().contains(value));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "value", "a\rb", "\r", "a b\tc" })
    public void validateNoNewLineAllowsValuesWithoutNewLine(String value) {
        assertDoesNotThrow(() -> SasImplUtils.validateNoNewLine(value, "SomeField"));
    }

    @Test
    public void validateNoNewLineAllowsNull() {
        assertDoesNotThrow(() -> SasImplUtils.validateNoNewLine(null, "SomeField"));
    }

    @Test
    public void validateEntriesNoNewLineAllowsNullAndEmptyAndValidEntries() {
        assertDoesNotThrow(() -> SasImplUtils.validateEntriesNoNewLine(null, "RequestHeaders"));
        assertDoesNotThrow(() -> SasImplUtils.validateEntriesNoNewLine(requestHeaders, "RequestHeaders"));

        requestHeaders.put("x-ms-header", "value\r");
        requestHeaders.put("x-ms-null-value", null);
        assertDoesNotThrow(() -> SasImplUtils.validateEntriesNoNewLine(requestHeaders, "RequestHeaders"));
    }

    @Test
    public void validateEntriesNoNewLineThrowsOnNewLineInKey() {
        requestHeaders.put("x-ms-header\r\nx-ms-injected", "value");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> SasImplUtils.validateEntriesNoNewLine(requestHeaders, "RequestHeaders"));

        assertTrue(e.getMessage().contains("RequestHeaders"));
        assertFalse(e.getMessage().contains("x-ms-injected"));
    }

    @Test
    public void validateEntriesNoNewLineThrowsOnNewLineInValue() {
        requestQueryParams.put("param", "value\ninjected");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> SasImplUtils.validateEntriesNoNewLine(requestQueryParams, "RequestQueryParameters"));

        assertTrue(e.getMessage().contains("RequestQueryParameters"));
        assertFalse(e.getMessage().contains("injected"));
    }
}
