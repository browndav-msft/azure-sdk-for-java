// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.queue.implementation.util;

import com.azure.core.util.Context;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.sas.SasIpRange;
import com.azure.storage.queue.models.UserDelegationKey;
import com.azure.storage.queue.sas.QueueSasPermission;
import com.azure.storage.queue.sas.QueueServiceSasSignatureValues;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that Queue SAS generation rejects caller-supplied string-to-sign fields that contain a newline.
 */
public class QueueSasNewLineValidationTests {
    private static final String KEY
        = Base64.getEncoder().encodeToString("fakeAccountKey".getBytes(StandardCharsets.UTF_8));
    private static final OffsetDateTime EXPIRY = OffsetDateTime.of(2030, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final String INJECTED = "injectedvalue";
    private static final String BAD = "\r\n" + INJECTED;

    private static QueueServiceSasSignatureValues validValues() {
        return new QueueServiceSasSignatureValues(EXPIRY, new QueueSasPermission().setReadPermission(true));
    }

    private static UserDelegationKey validKey() {
        return new UserDelegationKey().setSignedObjectId("oid")
            .setSignedTenantId("tid")
            .setSignedStart(EXPIRY.minusDays(1))
            .setSignedExpiry(EXPIRY)
            .setSignedService("q")
            .setSignedVersion("2027-03-07")
            .setSignedDelegatedUserTenantId("dtid")
            .setValue(KEY);
    }

    private static StorageSharedKeyCredential credential() {
        return new StorageSharedKeyCredential("account", KEY);
    }

    private static QueueSasImplUtil util(QueueServiceSasSignatureValues values) {
        return new QueueSasImplUtil(values, "queue");
    }

    private static void assertRejected(Executable executable, String fieldName) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, executable);
        assertTrue(e.getMessage().contains(fieldName), e.getMessage());
        assertFalse(e.getMessage().contains(INJECTED), e.getMessage());
    }

    @Test
    public void serviceSasRejectsNewLine() {
        QueueServiceSasSignatureValues ipValues = validValues().setSasIpRange(new SasIpRange().setIpMin("1.1" + BAD));
        assertRejected(() -> util(ipValues).generateSas(credential(), null, Context.NONE), "IPRange");
        assertRejected(
            () -> new QueueSasImplUtil(validValues(), "queue" + BAD).generateSas(credential(), null, Context.NONE),
            "QueueName");
        assertRejected(() -> util(new QueueServiceSasSignatureValues("policy" + BAD)).generateSas(credential(), null,
            Context.NONE), "Identifier");
        assertRejected(() -> util(validValues()).generateSas(new StorageSharedKeyCredential("account" + BAD, KEY), null,
            Context.NONE), "StorageSharedKeyCredential.AccountName");
    }

    @Test
    public void userDelegationSasRejectsNewLineInCommonFields() {
        QueueServiceSasSignatureValues ipValues = validValues().setSasIpRange(new SasIpRange().setIpMin("1.1" + BAD));
        assertRejected(() -> util(ipValues).generateUserDelegationSas(validKey(), "account", null, Context.NONE),
            "IPRange");
        assertRejected(() -> new QueueSasImplUtil(validValues(), "queue" + BAD).generateUserDelegationSas(validKey(),
            "account", null, Context.NONE), "QueueName");
        assertRejected(
            () -> util(validValues()).generateUserDelegationSas(validKey(), "account" + BAD, null, Context.NONE),
            "accountName");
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
            Arguments.of("DelegatedUserObjectId", null,
                (Consumer<QueueServiceSasSignatureValues>) v -> v.setDelegatedUserObjectId(BAD)));
    }

    @ParameterizedTest
    @MethodSource("userDelegationOnlyFields")
    public void userDelegationSasRejectsNewLineInDelegationFields(String fieldName,
        Consumer<UserDelegationKey> keyMutator, Consumer<QueueServiceSasSignatureValues> valuesMutator) {
        UserDelegationKey key = validKey();
        QueueServiceSasSignatureValues values = validValues();
        if (keyMutator != null) {
            keyMutator.accept(key);
        }
        if (valuesMutator != null) {
            valuesMutator.accept(values);
        }
        assertRejected(() -> util(values).generateUserDelegationSas(key, "account", null, Context.NONE), fieldName);
    }

    @SuppressWarnings("deprecation")
    @Test
    public void deprecatedGenerateSasQueryParametersRejectsNewLine() {
        assertRejected(() -> validValues().setQueueName("queue" + BAD).generateSasQueryParameters(credential()),
            "QueueName");
        assertRejected(() -> new QueueServiceSasSignatureValues("policy" + BAD).setQueueName("queue")
            .generateSasQueryParameters(credential()), "Identifier");
        assertRejected(
            () -> validValues().setQueueName("queue")
                .generateSasQueryParameters(new StorageSharedKeyCredential("account" + BAD, KEY)),
            "StorageSharedKeyCredential.AccountName");
    }

    @Test
    public void allowsCarriageReturn() {
        AtomicReference<String> serviceStringToSign = new AtomicReference<>();
        AtomicReference<String> udkStringToSign = new AtomicReference<>();

        assertDoesNotThrow(() -> util(new QueueServiceSasSignatureValues("policy\r")).generateSas(credential(),
            serviceStringToSign::set, Context.NONE));
        assertDoesNotThrow(() -> util(validValues().setDelegatedUserObjectId("duoid\r"))
            .generateUserDelegationSas(validKey(), "account", udkStringToSign::set, Context.NONE));

        assertNotNull(serviceStringToSign.get());
        assertTrue(serviceStringToSign.get().contains("\npolicy\r\n"), serviceStringToSign.get());
        assertTrue(udkStringToSign.get().contains("\nduoid\r\n"), udkStringToSign.get());
    }
}
