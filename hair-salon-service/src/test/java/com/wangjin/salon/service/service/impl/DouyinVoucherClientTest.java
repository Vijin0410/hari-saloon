package com.wangjin.salon.service.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;
import static org.junit.Assert.*;

public class DouyinVoucherClientTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test public void requiresExactCertificateAndSuccessfulResult() throws Exception {
        var data = json.readTree("""
                {"verify_results":[{"certificate_id":"123","result":0,"verify_id":"test"}]}
                """);
        assertEquals("VERIFIED", DouyinVoucherClient.verified(data,"123").status());
        assertEquals("UNKNOWN", DouyinVoucherClient.verified(data,"456").status());
        assertEquals("UNKNOWN", DouyinVoucherClient.verified(json.readTree("{}"),"123").status());
        assertEquals("UNKNOWN", DouyinVoucherClient.verified(json.readTree("""
                {"verify_results":[{"certificate_id":"123","result":2,"verify_id":"test"}]}
                """),"123").status());
    }

    @Test public void rejectsEmptyAndMultiUseCertificates() throws Exception {
        var data = json.readTree("""
                {"verify_token":"sample","certificates":[
                  {"status":1,"certificate_id":981238716235456111,"sku":{"title":"剪发"},"encrypted_code":"example"},
                  {"status":1,"certificate_id":2,"sku":{"title":"次卡"},"encrypted_code":"other","time_card":{}}
                ]}
                """);
        var result = DouyinVoucherClient.parsePreparation(data);
        assertEquals(1,result.tickets().size());
        assertEquals("981238716235456111", result.tickets().get(0).id());
        assertThrows(RuntimeException.class,()->DouyinVoucherClient.parsePreparation(json.readTree("{}")));
    }
}
