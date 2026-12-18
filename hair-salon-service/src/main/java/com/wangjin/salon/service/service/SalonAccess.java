package com.wangjin.salon.service.service;

import com.wangjin.common.security.util.SecurityUtils;
import org.springframework.stereotype.Component;

/** 供方法鉴权表达式复用框架的当前用户角色判断。 */
@Component("salonAccess")
public class SalonAccess {

    public boolean isRoot() {
        return SecurityUtils.isRoot();
    }
}
