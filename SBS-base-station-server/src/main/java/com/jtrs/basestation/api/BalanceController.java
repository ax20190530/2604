package com.jtrs.basestation.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.BalanceLog;
import com.jtrs.basestation.domain.BaseTerminal;
import com.jtrs.basestation.service.BalanceService;
import com.jtrs.basestation.service.StationService;
import com.jtrs.basestation.support.ApiException;

@Tag(name = "终端额度", description = "终端额度余额查询、额度流水与操作台充值")
@RestController
@RequestMapping("/api")
public class BalanceController {

    private final BalanceService balanceService;
    private final StationService stationService;

    public BalanceController(BalanceService balanceService, StationService stationService) {
        this.balanceService = balanceService;
        this.stationService = stationService;
    }

    @Operation(summary = "查询终端额度流水", description = "按时间倒序返回终端初始额度、充值及通话/短信/数据扣费流水")
    @GetMapping("/terminals/{account}/balance-logs")
    public List<BalanceLog> logs(@Parameter(description = "终端账号") @PathVariable String account) {
        return balanceService.logs(account);
    }

    @Operation(summary = "操作台为终端充值", description = "请求体 amount 为正数（单位：额度），充值后写入额度流水与操作审计")
    @PostMapping("/terminals/{account}/recharge")
    public BaseTerminal recharge(@Parameter(description = "终端账号") @PathVariable String account,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestAttribute("consoleAccount") String operator) {
        if (body == null || body.get("amount") == null) {
            throw ApiException.badRequest("请填写充值额度 amount");
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(String.valueOf(body.get("amount")).trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("充值额度格式不正确");
        }
        return stationService.rechargeBalance(account, amount, operator);
    }
}
