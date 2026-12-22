package com.jtrs.basestation.dto;

/** 操作台登录响应。 */
public class LoginResponse {

    private final String token;
    private final String account;

    public LoginResponse(String token, String account) {
        this.token = token;
        this.account = account;
    }

    public String getToken() {
        return token;
    }

    public String getAccount() {
        return account;
    }
}
