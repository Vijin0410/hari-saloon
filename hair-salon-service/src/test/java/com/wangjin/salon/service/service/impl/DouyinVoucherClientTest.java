package com.wangjin.salon.service.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.salon.service.model.form.DouyinPrepareForm;
import jakarta.validation.constraints.Pattern;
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

    @Test public void scanDecodesExactlyOnce() throws Exception {
        assertEquals("AA+B+/=", DouyinVoucherClient.scanObject("https://example.org/?a=1&object_id=AA+B%2B%2F%3D&b=2"));
        for (String url : new String[]{"", "?object_id=", "?object_id=a&object_id=b", "?object_id=%zz"})
            assertThrows(RuntimeException.class, () -> DouyinVoucherClient.scanObject(url));
        var pattern = DouyinPrepareForm.class.getDeclaredField("code")
                .getAnnotation(Pattern.class).regexp();
        assertTrue("000012".matches(pattern));
        assertTrue("https://v.douyin.com/a_2-b/".matches(pattern));
        assertFalse("https://v.douyin.com.example.org/abc".matches(pattern));
        assertFalse("https://v.douyin.com/../".matches(pattern));
    }

    @Test public void rejectsEmptyAndMultiUseCertificates() throws Exception {
        var data = json.readTree("""
                {"verify_token":"sample","certificates":[
                  {"status":1,"certificate_id":981238716235456111,"sku":{"title":"剪发","sku_id":"01","product_id":"02"},"amount":{"pay_amount":4880},"encrypted_code":"example"},
                  {"status":1,"certificate_id":2,"sku":{"title":"次卡"},"encrypted_code":"other","time_card":{}}
                ]}
                """);
        var result = DouyinVoucherClient.parsePreparation(data);
        assertEquals(1,result.tickets().size());
        assertEquals("01", result.tickets().get(0).sku());
        assertEquals("48.80", result.tickets().get(0).paid().toPlainString());
        assertEquals("981238716235456111", result.tickets().get(0).id());
        assertThrows(RuntimeException.class,()->DouyinVoucherClient.parsePreparation(json.readTree("{}")));
    }
}
