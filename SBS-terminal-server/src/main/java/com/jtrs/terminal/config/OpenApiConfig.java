package com.jtrs.terminal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/** 在线接口文档（/doc.html）基础信息与 Bearer Token 鉴权声明。 */
@Configuration
public class OpenApiConfig {

    private static final String SCHEME = "bearerAuth";

    @Bean
    public OpenAPI jtrsOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("JTRS 值守工作台后台接口")
                        .version("1.0.0")
                        .description("电台通信终端值守工作台后台服务。除健康检查与登录外，"
                                + "其余接口需先点击右上角 Authorize 填入登录返回的 token。"))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("UUID")
                        .description("登录接口返回的 token，无需手动加 Bearer 前缀")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME));
    }
}
