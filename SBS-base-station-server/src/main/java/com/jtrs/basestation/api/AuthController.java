package com.jtrs.basestation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.auth.AuthService;
import com.jtrs.basestation.dto.LoginResponse;
import com.jtrs.basestation.support.ApiException;

import javax.servlet.http.HttpServletRequest;

@Tag(name = "操作台认证", description = "基站操作台登录与退出")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** 操作台登录请求体（标准 JavaBean，供 Jackson 反序列化）。 */
    public static class LoginRequest {
        private String account;
        private String password;

        public String getAccount() {
            return account;
        }

        public void setAccount(String account) {
            this.account = account;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    @Operation(summary = "操作台登录", description = "演示模式，任意非空账号密码均登录成功，返回令牌")
    @PostMapping("/login")
    public LoginResponse login(@RequestBody(required = false) LoginRequest request) {
        if (request == null || isBlank(request.getAccount()) || isBlank(request.getPassword())) {
            throw ApiException.badRequest("请输入账号和密码");
        }
        String account = request.getAccount().trim();
        return new LoginResponse(authService.issue(account), account);
    }

    @Operation(summary = "操作台退出登录", description = "注销当前请求携带的令牌")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        Object token = request.getAttribute("token");
        if (token != null) {
            authService.revoke(token.toString());
        }
        return ResponseEntity.noContent().build();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
