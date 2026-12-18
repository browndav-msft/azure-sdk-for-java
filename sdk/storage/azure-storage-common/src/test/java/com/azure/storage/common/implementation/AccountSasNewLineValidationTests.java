// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.common.implementation;

import com.azure.core.util.Context;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.sas.AccountSasPermission;
import com.azure.storage.common.sas.AccountSasResourceType;
import com.azure.storage.common.sas.AccountSasService;
import com.azure.storage.common.sas.AccountSasSignatureValues;
import com.azure.storage.common.sas.SasIpRange;
import com.azure.storage.common.sas.SasProtocol;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that account SAS generation rejects caller-supplied string-to-sign fields that contain a newline.
 */
public class AccountSasNewLineValidationTests {
    private static final String KEY
        = Base64.getEncoder().encodeToString("fakeAccountKey".getBytes(StandardCharsets.UTF_8));
    private static final OffsetDateTime EXPIRY = OffsetDateTime.of(2030, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final String INJECTED = "injectedvalue";

    private static AccountSasSignatureValues validValues() {
        return new AccountSasSignatureValues(EXPIRY, AccountSasPermission.parse("rwdl"),
            AccountSasService.parse("bfqt"), AccountSasResourceType.parse("sco"));
    }

    private static StorageSharedKeyCredential credential(String accountName) {
        return new StorageSharedKeyCredential(accountName, KEY);
    }

    private static void assertRejected(AccountSasSignatureValues values, String encryptionScope, String accountName,
        String fieldName) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> new AccountSasImplUtil(values, encryptionScope).generateSas(credential(accountName), Context.NONE));
        assertTrue(e.getMessage().contains(fieldName), e.getMessage());
        assertFalse(e.getMessage().contains(INJECTED), e.getMessage());
    }

    @Test
    public void rejectsNewLineInServices() {
        assertRejected(validValues().setServices("b\r\n" + INJECTED), null, "account", "Services");
    }

    @Test
    public void rejectsNewLineInResourceTypes() {
        assertRejected(validValues().setResourceTypes("s\n" + INJECTED), null, "account", "ResourceTypes");
    }

    @Test
    public void rejectsNewLineInIpRange() {
        assertRejected(validValues().setSasIpRange(new SasIpRange().setIpMin("1.1.1.1\n" + INJECTED)), null, "account",
            "IPRange");
    }

    @Test
    public void rejectsNewLineInEncryptionScope() {
        assertRejected(validValues(), "scope\r\n" + INJECTED, "account", "EncryptionScope");
    }

    @Test
    public void rejectsNewLineInAccountName() {
        assertRejected(validValues(), null, "account\n" + INJECTED, "StorageSharedKeyCredential.AccountName");
    }

    @Test
    public void deprecatedGenerateSasQueryParametersRejectsNewLine() {
        @SuppressWarnings("deprecation")
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> validValues().setServices("b\r\n" + INJECTED).generateSasQueryParameters(credential("account")));
        assertTrue(e.getMessage().contains("Services"), e.getMessage());
        assertFalse(e.getMessage().contains(INJECTED), e.getMessage());
    }

    @Test
    public void allowsCarriageReturnAndProducesUnchangedStringToSign() {
        AccountSasSignatureValues values
            = validValues().setSasIpRange(new SasIpRange().setIpMin("1.1.1.1\r")).setProtocol(SasProtocol.HTTPS_ONLY);
        AtomicReference<String> stringToSign = new AtomicReference<>();

        new AccountSasImplUtil(values, "scope\r").generateSas(credential("account"), stringToSign::set, Context.NONE);

        String expected = String.join("\n", "account", "rwdl", "bqtf", "sco", "",
            Constants.ISO_8601_UTC_DATE_FORMATTER.format(EXPIRY), "1.1.1.1\r", SasProtocol.HTTPS_ONLY.toString(),
            Constants.SAS_SERVICE_VERSION, "scope\r", "");
        assertEquals(expected, stringToSign.get());
    }
}
