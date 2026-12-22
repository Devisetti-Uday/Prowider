package com.prowider.service;

import com.prowider.config.AppProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CoreRulesAndSecurityTest {

    @Test
    void allocationRulesEnforceThreeProvidersPerService() {
        var s1 = AllocationRules.forServiceCode("SERVICE_1");
        assertEquals(1, s1.mandatoryProviders().size());
        assertEquals("Provider 1", s1.mandatoryProviders().getFirst());
        assertEquals(2, s1.poolPickCount());
        assertEquals(3, s1.mandatoryProviders().size() + s1.poolPickCount());
        assertFalse(s1.poolProviders().contains("Provider 1"));

        var s2 = AllocationRules.forServiceCode("SERVICE_2");
        assertEquals(1, s2.mandatoryProviders().size());
        assertEquals("Provider 5", s2.mandatoryProviders().getFirst());
        assertEquals(2, s2.poolPickCount());
        assertEquals(3, s2.mandatoryProviders().size() + s2.poolPickCount());
        assertFalse(s2.poolProviders().contains("Provider 5"));

        var s3 = AllocationRules.forServiceCode("SERVICE_3");
        assertEquals(2, s3.mandatoryProviders().size());
        assertTrue(s3.mandatoryProviders().contains("Provider 1"));
        assertTrue(s3.mandatoryProviders().contains("Provider 4"));
        assertEquals(1, s3.poolPickCount());
        assertEquals(3, s3.mandatoryProviders().size() + s3.poolPickCount());
        assertEquals(6, s3.poolProviders().size());
    }

    @Test
    void hmacSignatureVerificationUsesConstantTimeAndDetectsTampering() {
        AppProperties props = new AppProperties();
        props.setWebhookSecret("super-secret-test-key");
        props.setAdminTestKey("admin-secret-123");

        HmacSignatureService svc = new HmacSignatureService(props);
        String payload = "{\"eventId\":\"evt_1\",\"externalOrderId\":\"ORD-1\",\"status\":\"SUCCESS\"}";
        String sig = svc.computeSignature(payload);

        assertTrue(svc.verifySignature(payload, sig));
        assertTrue(svc.verifySignature(payload, "sha256=" + sig));
        assertFalse(svc.verifySignature(payload + " ", sig));
        assertFalse(svc.verifySignature(payload, "0000" + sig.substring(4)));
        assertFalse(svc.verifySignature(payload, null));
        assertFalse(svc.verifySignature(payload, ""));

        assertTrue(svc.verifyAdminKey("admin-secret-123"));
        assertFalse(svc.verifyAdminKey("wrong-key"));
        assertFalse(svc.verifyAdminKey(null));
    }
}
