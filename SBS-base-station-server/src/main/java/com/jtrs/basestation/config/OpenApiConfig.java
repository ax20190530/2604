package com.jtrs.basestation.config;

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
    public OpenAPI baseStationOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SBS 基站系统后台接口")
                        .version("1.0.0")
                        .description("基站系统后台服务：终端接入接口（/api/station/**，需请求头 X-Terminal-Account）"
                                + "与操作台管理接口（其余 /api/**，需 Authorize 填入操作台登录 token）。"))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("UUID")
                        .description("操作台登录接口返回的 token，无需手动加 Bearer 前缀")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME));
    }
}
