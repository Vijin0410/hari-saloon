package com.wangjin.salon.service.config;

import org.openapitools.jackson.nullable.JsonNullableModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 注册部分更新所需的缺省值与显式空值支持。 */
@Configuration
public class NullableJacksonConfig {
    @Bean
    public JsonNullableModule jsonNullableModule() {
        return new JsonNullableModule();
    }
}
