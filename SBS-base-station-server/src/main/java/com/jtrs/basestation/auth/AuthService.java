package com.jtrs.basestation.auth;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/** 操作台登录令牌仓库（内存存储，服务重启后失效）。 */
@Component
public class AuthService {

    private final Map<String, String> tokens = new ConcurrentHashMap<>();

    public String issue(String account) {
        String token = UUID.randomUUID().toString();
        tokens.put(token, account);
        return token;
    }

    public boolean isValid(String token) {
        return token != null && tokens.containsKey(token);
    }

    public String accountOf(String token) {
        return token == null ? null : tokens.get(token);
    }

    public void revoke(String token) {
        if (token != null) {
            tokens.remove(token);
        }
    }
}
