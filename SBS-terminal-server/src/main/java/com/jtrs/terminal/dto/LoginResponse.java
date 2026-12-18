package com.jtrs.terminal.dto;

/** 登录响应。 */
public final class LoginResponse {

    private final String token;
    private final AppState state;

    public LoginResponse(String token, AppState state) {
        this.token = token;
        this.state = state;
    }

    public String token() {
        return token;
    }

    public AppState state() {
        return state;
    }
}
