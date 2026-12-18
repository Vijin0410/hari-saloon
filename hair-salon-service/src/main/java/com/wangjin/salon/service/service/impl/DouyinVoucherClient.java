package com.wangjin.salon.service.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.exception.BizException;
import com.wangjin.salon.service.model.entity.SalonDouyinVoucher;
import com.wangjin.salon.service.util.Sm4Cipher;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

/** 只支持抖音发码的普通单次团购。固定平台地址，不访问用户输入的短链。 */
@Component
@RequiredArgsConstructor
public class DouyinVoucherClient {
    private static final String API = "https://open.douyin.com/goodlife/v1/fulfilment/certificate/";
    private final Environment env;
    private final ObjectMapper json;
    private final Sm4Cipher cipher;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    record Ticket(String id, String title, String encryptedCode) {}
    record Preparation(String token, List<Ticket> tickets) {}
    record Outcome(String status, String verifyId) {}

    String poi(Long tenant, Long store) {
        String value = env.getProperty("SALON_DOUYIN_POI_" + tenant + "_" + store, "");
        if ("DEMO".equals(value)) return value;
        if (!value.matches("[0-9]{1,32}")) throw new BizException("门店尚未绑定抖音 POI，请联系管理员");
        if (env.getProperty("SALON_DOUYIN_ACCESS_TOKEN_" + tenant, "").isBlank())
            throw new BizException("抖音应用尚未配置访问令牌");
        return value;
    }

    Preparation prepare(Long tenant, String poi, String code) {
        if ("DEMO".equals(poi)) {
            if (!code.matches("88000[12]")) throw new BizException("演示券无效，请使用 880001 或 880002");
            List<Ticket> tickets = new ArrayList<>();
            tickets.add(new Ticket("TEST-" + code.charAt(5) + "-A", "精致洗剪吹 · 单人", "demo-a"));
            if ("880002".equals(code)) tickets.add(new Ticket("TEST-2-B", "头皮舒缓护理 · 单人", "demo-b"));
            return new Preparation(UUID.randomUUID().toString(), tickets);
        }
        return parsePreparation(call(tenant, "prepare", Map.of("code", code, "poi_id", poi), null));
    }

    static Preparation parsePreparation(JsonNode data) {
        String token = data.path("verify_token").asText("");
        List<Ticket> tickets = new ArrayList<>();
        for (JsonNode item : data.path("certificates")) {
            String id = item.path("certificate_id").asText("");
            String title = item.path("sku").path("title").asText("");
            String encrypted = item.path("encrypted_code").asText("");
            if (item.hasNonNull("time_card") || item.hasNonNull("period_card")
                    || item.path("status").asInt(-1) != 1 || id.isBlank() || title.isBlank() || encrypted.isBlank()) continue;
            tickets.add(new Ticket(id, title, encrypted));
        }
        if (token.isBlank() || tickets.isEmpty()) throw new BizException("该门店暂无可用的普通团购券");
        return new Preparation(token, tickets);
    }

    Outcome verify(SalonDouyinVoucher row) {
        if ("DEMO".equals(row.getPoiId())) return new Outcome("VERIFIED", "DEMO-" + row.getId());
        JsonNode data = call(row.getTenantId(), "verify", Map.of(), Map.of("poi_id", row.getPoiId(),
                "verify_token", cipher.decrypt(row.getTokenCipher()),
                "encrypted_codes", List.of(cipher.decrypt(row.getCodeCipher()))));
        return verified(data, row.getCertificateId());
    }

    static Outcome verified(JsonNode data, String certificateId) {
        JsonNode results = data.path("verify_results");
        JsonNode first = results.path(0);
        if (results.size() != 1 || first.path("result").asInt(-1) != 0
                || !certificateId.equals(first.path("certificate_id").asText())
                || first.path("verify_id").asText("").isBlank()) return new Outcome("UNKNOWN", null);
        return new Outcome("VERIFIED", first.path("verify_id").asText());
    }

    void cancel(SalonDouyinVoucher row) {
        if (!"DEMO".equals(row.getPoiId())) {
            call(row.getTenantId(), "cancel", Map.of(), Map.of("certificate_id", row.getCertificateId(),
                    "verify_id", row.getVerifyId(), "cancel_token", "salon-" + row.getId()));
        }
    }

    Outcome check(SalonDouyinVoucher row) {
        if ("DEMO".equals(row.getPoiId())) {
            return row.getVerifyId() == null ? new Outcome("VERIFIED", "DEMO-" + row.getId())
                    : new Outcome("CANCELLED", row.getVerifyId());
        }
        JsonNode cert = call(row.getTenantId(), "get",
                Map.of("encrypted_code", cipher.decrypt(row.getCodeCipher())), null).path("certificate");
        if (!row.getCertificateId().equals(cert.path("certificate_id").asText()))
            throw new BizException("平台券标识不匹配，请到抖音来客核对");
        // 仅采信具有本次核销流水的撤销记录，不据券状态猜测未知请求属于本店。
        for (JsonNode r : cert.path("cancel_verify_records")) {
            if (row.getVerifyId() != null && row.getVerifyId().equals(r.path("verify_id").asText()))
                return new Outcome("CANCELLED", row.getVerifyId());
        }
        throw new BizException("平台券状态码 " + cert.path("status").asInt(-1)
                + "，缺少可匹配的本次流水，请在抖音来客核对，勿重复核销");
    }

    private JsonNode call(Long tenant, String action, Map<String,String> query, Map<String,Object> body) {
        try {
            UriComponentsBuilder uri = UriComponentsBuilder.fromHttpUrl(API + action + "/");
            query.keySet().forEach(k -> uri.queryParam(k, "{" + k + "}"));
            HttpRequest.Builder req = HttpRequest.newBuilder(uri.encode().buildAndExpand(query).toUri())
                    .timeout(Duration.ofSeconds(8)).header("Content-Type", "application/json")
                    .header("access-token", env.getRequiredProperty("SALON_DOUYIN_ACCESS_TOKEN_" + tenant));
            if (body != null) req.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            HttpResponse<String> response = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new BizException("抖音请求失败，请核对授权和平台状态");
            JsonNode root = json.readTree(response.body());
            JsonNode data = root.path("data");
            if (data.path("error_code").asInt(-1) != 0 || root.path("extra").path("error_code").asInt(-1) != 0)
                throw new BizException("抖音未确认成功，请核对券码、门店及应用授权");
            return data;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("抖音请求中断");
        } catch (java.io.IOException e) {
            throw new BizException("抖音响应异常，请核对平台记录");
        }
    }
}
