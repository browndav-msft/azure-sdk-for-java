// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.file.share.implementation.util;

import com.azure.core.util.Context;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.sas.SasIpRange;
import com.azure.storage.file.share.models.UserDelegationKey;
import com.azure.storage.file.share.sas.ShareFileSasPermission;
import com.azure.storage.file.share.sas.ShareServiceSasSignatureValues;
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
 * Verifies that Share SAS generation rejects caller-supplied string-to-sign fields that contain a newline.
 */
public class ShareSasNewLineValidationTests {
    private static final String KEY
        = Base64.getEncoder().encodeToString("fakeAccountKey".getBytes(StandardCharsets.UTF_8));
    private static final OffsetDateTime EXPIRY = OffsetDateTime.of(2030, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final String INJECTED = "injectedvalue";
    private static final String BAD = "\r\n" + INJECTED;

    private static ShareServiceSasSignatureValues validValues() {
        return new ShareServiceSasSignatureValues(EXPIRY, new ShareFileSasPermission().setReadPermission(true));
    }

    private static UserDelegationKey validKey() {
        return new UserDelegationKey().setSignedObjectId("oid")
            .setSignedTenantId("tid")
            .setSignedStart(EXPIRY.minusDays(1))
            .setSignedExpiry(EXPIRY)
            .setSignedService("f")
            .setSignedVersion("2027-03-07")
            .setSignedDelegatedUserTenantId("dtid")
            .setValue(KEY);
    }

    private static StorageSharedKeyCredential credential() {
        return new StorageSharedKeyCredential("account", KEY);
    }

    private static ShareSasImplUtil util(ShareServiceSasSignatureValues values) {
        return new ShareSasImplUtil(values, "share", "dir/file");
    }

    private static void assertRejected(Executable executable, String fieldName) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, executable);
        assertTrue(e.getMessage().contains(fieldName), e.getMessage());
        assertFalse(e.getMessage().contains(INJECTED), e.getMessage());
    }

    private static Stream<Arguments> commonFields() {
        return Stream.of(
            Arguments.of("IPRange",
                (Consumer<ShareServiceSasSignatureValues>) v -> v
                    .setSasIpRange(new SasIpRange().setIpMin("1.1.1.1" + BAD))),
            Arguments.of("CacheControl", (Consumer<ShareServiceSasSignatureValues>) v -> v.setCacheControl(BAD)),
            Arguments.of("ContentDisposition",
                (Consumer<ShareServiceSasSignatureValues>) v -> v.setContentDisposition(BAD)),
            Arguments.of("ContentEncoding", (Consumer<ShareServiceSasSignatureValues>) v -> v.setContentEncoding(BAD)),
            Arguments.of("ContentLanguage", (Consumer<ShareServiceSasSignatureValues>) v -> v.setContentLanguage(BAD)),
            Arguments.of("ContentType", (Consumer<ShareServiceSasSignatureValues>) v -> v.setContentType(BAD)));
    }

    @ParameterizedTest
    @MethodSource("commonFields")
    public void serviceSasRejectsNewLine(String fieldName, Consumer<ShareServiceSasSignatureValues> mutator) {
        ShareServiceSasSignatureValues values = validValues();
        mutator.accept(values);
        assertRejected(() -> util(values).generateSas(credential(), null, Context.NONE), fieldName);
    }

    @ParameterizedTest
    @MethodSource("commonFields")
    public void userDelegationSasRejectsNewLine(String fieldName, Consumer<ShareServiceSasSignatureValues> mutator) {
        ShareServiceSasSignatureValues values = validValues();
        mutator.accept(values);
        assertRejected(() -> util(values).generateUserDelegationSas(validKey(), "account", null, Context.NONE),
            fieldName);
    }

    @Test
    public void serviceSasRejectsNewLineInIdentifier() {
        ShareServiceSasSignatureValues values = new ShareServiceSasSignatureValues("policy" + BAD);
        assertRejected(() -> util(values).generateSas(credential(), null, Context.NONE), "Identifier");
    }

    @Test
    public void serviceSasRejectsNewLineInNames() {
        assertRejected(() -> new ShareSasImplUtil(validValues(), "share" + BAD, "dir/file").generateSas(credential(),
            null, Context.NONE), "ShareName");
        assertRejected(() -> new ShareSasImplUtil(validValues(), "share", "dir/file" + BAD).generateSas(credential(),
            null, Context.NONE), "FilePath");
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
            Arguments.of("DelegatedUserObjectId", null,
                (Consumer<ShareServiceSasSignatureValues>) v -> v.setDelegatedUserObjectId(BAD)));
    }

    @ParameterizedTest
    @MethodSource("userDelegationOnlyFields")
    public void userDelegationSasRejectsNewLineInDelegationFields(String fieldName,
        Consumer<UserDelegationKey> keyMutator, Consumer<ShareServiceSasSignatureValues> valuesMutator) {
        UserDelegationKey key = validKey();
        ShareServiceSasSignatureValues values = validValues();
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

    @SuppressWarnings("deprecation")
    @Test
    public void deprecatedGenerateSasQueryParametersRejectsNewLine() {
        assertRejected(() -> validValues().setShareName("share")
            .setFilePath("dir/file")
            .setContentType(BAD)
            .generateSasQueryParameters(credential()), "ContentType");
        assertRejected(() -> validValues().setShareName("share" + BAD)
            .setFilePath("dir/file")
            .generateSasQueryParameters(credential()), "ShareName");
        assertRejected(
            () -> validValues().setShareName("share")
                .setFilePath("dir/file")
                .generateSasQueryParameters(new StorageSharedKeyCredential("account" + BAD, KEY)),
            "StorageSharedKeyCredential.AccountName");
    }

    @Test
    public void allowsCarriageReturn() {
        ShareServiceSasSignatureValues values = validValues().setContentType("text/plain\r");
        AtomicReference<String> serviceStringToSign = new AtomicReference<>();
        AtomicReference<String> udkStringToSign = new AtomicReference<>();

        assertDoesNotThrow(() -> util(values).generateSas(credential(), serviceStringToSign::set, Context.NONE));
        assertDoesNotThrow(() -> util(values.setDelegatedUserObjectId("duoid\r")).generateUserDelegationSas(validKey(),
            "account", udkStringToSign::set, Context.NONE));

        assertNotNull(serviceStringToSign.get());
        assertTrue(serviceStringToSign.get().endsWith("\ntext/plain\r"), serviceStringToSign.get());
        assertTrue(udkStringToSign.get().contains("\nduoid\r\n"), udkStringToSign.get());
    }
}
