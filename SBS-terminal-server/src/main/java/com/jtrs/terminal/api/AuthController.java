package com.jtrs.terminal.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.LoginResponse;
import com.jtrs.terminal.service.TerminalService;
import com.jtrs.terminal.support.ApiException;

import javax.servlet.http.HttpServletRequest;

@Tag(name = "认证管理", description = "终端演示登录与会话退出")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final TerminalService terminalService;

    public AuthController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    /** 任意非空账号密码均视为演示登录成功。 */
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

    @Operation(summary = "账号登录", description = "演示模式，任意非空账号密码均登录成功，返回令牌")
    @PostMapping("/login")
    public LoginResponse login(@RequestBody(required = false) LoginRequest request) {
        if (request == null || isBlank(request.getAccount()) || isBlank(request.getPassword())) {
            throw ApiException.badRequest("请输入账号和密码");
        }
        return terminalService.login(request.getAccount().trim());
    }

    @Operation(summary = "退出登录", description = "注销当前请求携带的令牌")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        Object token = request.getAttribute("token");
        terminalService.logout(token == null ? null : token.toString());
        return ResponseEntity.noContent().build();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
