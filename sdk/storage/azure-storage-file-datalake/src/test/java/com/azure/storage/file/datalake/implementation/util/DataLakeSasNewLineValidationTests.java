// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.file.datalake.implementation.util;

import com.azure.core.util.Context;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.sas.SasIpRange;
import com.azure.storage.file.datalake.models.UserDelegationKey;
import com.azure.storage.file.datalake.sas.DataLakeServiceSasSignatureValues;
import com.azure.storage.file.datalake.sas.PathSasPermission;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that Data Lake SAS generation rejects caller-supplied string-to-sign fields that contain a newline.
 */
public class DataLakeSasNewLineValidationTests {
    private static final String KEY
        = Base64.getEncoder().encodeToString("fakeAccountKey".getBytes(StandardCharsets.UTF_8));
    private static final OffsetDateTime EXPIRY = OffsetDateTime.of(2030, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final String INJECTED = "injectedvalue";
    private static final String BAD = "\r\n" + INJECTED;

    private static DataLakeServiceSasSignatureValues validValues() {
        return new DataLakeServiceSasSignatureValues(EXPIRY, new PathSasPermission().setReadPermission(true));
    }

    private static UserDelegationKey validKey() {
        return new UserDelegationKey().setSignedObjectId("oid")
            .setSignedTenantId("tid")
            .setSignedStart(EXPIRY.minusDays(1))
            .setSignedExpiry(EXPIRY)
            .setSignedService("b")
            .setSignedVersion("2027-03-07")
            .setSignedDelegatedUserTenantId("dtid")
            .setValue(KEY);
    }

    private static StorageSharedKeyCredential credential() {
        return new StorageSharedKeyCredential("account", KEY);
    }

    private static DataLakeSasImplUtil util(DataLakeServiceSasSignatureValues values) {
        return new DataLakeSasImplUtil(values, "filesystem", "dir/file", false);
    }

    private static void assertRejected(Executable executable, String fieldName) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, executable);
        assertTrue(e.getMessage().contains(fieldName), e.getMessage());
        assertFalse(e.getMessage().contains(INJECTED), e.getMessage());
    }

    private static Stream<Arguments> commonFields() {
        return Stream.of(
            Arguments.of("IPRange",
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v
                    .setSasIpRange(new SasIpRange().setIpMin("1.1.1.1" + BAD))),
            Arguments.of("CacheControl", (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setCacheControl(BAD)),
            Arguments.of("ContentDisposition",
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setContentDisposition(BAD)),
            Arguments.of("ContentEncoding",
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setContentEncoding(BAD)),
            Arguments.of("ContentLanguage",
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setContentLanguage(BAD)),
            Arguments.of("ContentType", (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setContentType(BAD)),
            Arguments.of("EncryptionScope",
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setEncryptionScope(BAD)));
    }

    @ParameterizedTest
    @MethodSource("commonFields")
    public void serviceSasRejectsNewLine(String fieldName, Consumer<DataLakeServiceSasSignatureValues> mutator) {
        DataLakeServiceSasSignatureValues values = validValues();
        mutator.accept(values);
        assertRejected(() -> util(values).generateSas(credential(), null, Context.NONE), fieldName);
    }

    @ParameterizedTest
    @MethodSource("commonFields")
    public void userDelegationSasRejectsNewLine(String fieldName, Consumer<DataLakeServiceSasSignatureValues> mutator) {
        DataLakeServiceSasSignatureValues values = validValues();
        mutator.accept(values);
        assertRejected(() -> util(values).generateUserDelegationSas(validKey(), "account", null, Context.NONE),
            fieldName);
    }

    @Test
    public void serviceSasRejectsNewLineInIdentifier() {
        DataLakeServiceSasSignatureValues values = new DataLakeServiceSasSignatureValues("policy" + BAD);
        assertRejected(() -> util(values).generateSas(credential(), null, Context.NONE), "Identifier");
    }

    @Test
    public void serviceSasRejectsNewLineInNames() {
        assertRejected(() -> new DataLakeSasImplUtil(validValues(), "filesystem" + BAD, "dir/file", false)
            .generateSas(credential(), null, Context.NONE), "FileSystemName");
        assertRejected(() -> new DataLakeSasImplUtil(validValues(), "filesystem", "dir/file" + BAD, false)
            .generateSas(credential(), null, Context.NONE), "Path");
        assertRejected(() -> util(validValues()).generateSas(new StorageSharedKeyCredential("account" + BAD, KEY), null,
            Context.NONE), "StorageSharedKeyCredential.AccountName");
    }

    private static Stream<Arguments> userDelegationOnlyFields() {
        return Stream.of(
            Arguments.of("UserDelegationKey.SignedObjectId",
                (Consumer<UserDelegationKey>) k -> k.setSignedObjectId(BAD), null),
            Arguments.of("UserDelegationKey.SignedTenantId",
                (Consumer<UserDelegationKey>) k -> k.setSignedTenantId(BAD), null),
            Arguments.of("UserDelegationKey.SignedService", (Consumer<UserDelegationKey>) k -> k.setSignedService(BAD),
                null),
            Arguments.of("UserDelegationKey.SignedVersion", (Consumer<UserDelegationKey>) k -> k.setSignedVersion(BAD),
                null),
            Arguments.of("UserDelegationKey.SignedDelegatedUserTenantId",
                (Consumer<UserDelegationKey>) k -> k.setSignedDelegatedUserTenantId(BAD), null),
            Arguments.of("PreauthorizedAgentObjectId", null,
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setPreauthorizedAgentObjectId(BAD)),
            Arguments.of("AgentObjectId", null,
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setAgentObjectId(BAD)),
            Arguments.of("CorrelationId", null,
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setCorrelationId(BAD)),
            Arguments.of("DelegatedUserObjectId", null,
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v.setDelegatedUserObjectId(BAD)),
            Arguments.of("RequestHeaders", null,
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v
                    .setRequestHeaders(Collections.singletonMap("x-ms-header" + BAD, "value"))),
            Arguments.of("RequestHeaders", null,
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v
                    .setRequestHeaders(Collections.singletonMap("x-ms-header", "value" + BAD))),
            Arguments.of("RequestQueryParameters", null,
                (Consumer<DataLakeServiceSasSignatureValues>) v -> v
                    .setRequestQueryParameters(Collections.singletonMap("param" + BAD, "value"))),
            Arguments.of("RequestQueryParameters", null, (Consumer<DataLakeServiceSasSignatureValues>) v -> v
                .setRequestQueryParameters(Collections.singletonMap("param", "value" + BAD))));
    }

    @ParameterizedTest
    @MethodSource("userDelegationOnlyFields")
    public void userDelegationSasRejectsNewLineInDelegationFields(String fieldName,
        Consumer<UserDelegationKey> keyMutator, Consumer<DataLakeServiceSasSignatureValues> valuesMutator) {
        UserDelegationKey key = validKey();
        DataLakeServiceSasSignatureValues values = validValues();
        if (keyMutator != null) {
            keyMutator.accept(key);
        }
        if (valuesMutator != null) {
            valuesMutator.accept(values);
        }
        assertRejected(() -> util(values).generateUserDelegationSas(key, "account", null, Context.NONE), fieldName);
    }

    @Test
    public void userDelegationSasRejectsNewLineInAccountName() {
        assertRejected(
            () -> util(validValues()).generateUserDelegationSas(validKey(), "account" + BAD, null, Context.NONE),
            "accountName");
    }

    @Test
    public void allowsCarriageReturn() {
        DataLakeServiceSasSignatureValues values = validValues().setContentType("text/plain\r")
            .setCorrelationId("correlation\r")
            .setRequestHeaders(Collections.singletonMap("x-ms-header\r", "value\r"));
        AtomicReference<String> serviceStringToSign = new AtomicReference<>();
        AtomicReference<String> udkStringToSign = new AtomicReference<>();

        assertDoesNotThrow(() -> util(values).generateSas(credential(), serviceStringToSign::set, Context.NONE));
        assertDoesNotThrow(
            () -> util(values).generateUserDelegationSas(validKey(), "account", udkStringToSign::set, Context.NONE));

        assertNotNull(serviceStringToSign.get());
        assertTrue(serviceStringToSign.get().endsWith("\ntext/plain\r"), serviceStringToSign.get());
        assertTrue(udkStringToSign.get().contains("\ncorrelation\r\n"), udkStringToSign.get());
        assertTrue(udkStringToSign.get().contains("x-ms-header\r:value\r"), udkStringToSign.get());
    }
}
