package com.jtrs.basestation.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import com.jtrs.basestation.domain.BalanceLog;
import com.jtrs.basestation.domain.BaseTerminal;
import com.jtrs.basestation.repo.BalanceLogRepository;
import com.jtrs.basestation.repo.BaseTerminalRepository;
import com.jtrs.basestation.support.Defaults;

/** 终端额度余额与扣费流水：初始 100.00，通话 0.50/秒，短信 1.00/条，数据 0.01/(kbps·秒)。 */
@Service
public class BalanceService {

    private static final Logger log = LoggerFactory.getLogger(BalanceService.class);

    private final BaseTerminalRepository terminalRepo;
    private final BalanceLogRepository logRepo;

    public BalanceService(BaseTerminalRepository terminalRepo, BalanceLogRepository logRepo) {
        this.terminalRepo = terminalRepo;
        this.logRepo = logRepo;
    }

    /** 服务启动后为历史终端补齐初始额度 100.00。 */
    @EventListener(ApplicationReadyEvent.class)
    public void initExistingTerminals() {
        for (BaseTerminal terminal : terminalRepo.findAll()) {
            if (terminal.getBalance() == null) {
                terminal.setBalance(Defaults.INITIAL_BALANCE);
                terminalRepo.save(terminal);
                writeLog(terminal.getAccount(), "INIT", Defaults.INITIAL_BALANCE,
                        Defaults.INITIAL_BALANCE, "基站初始化终端额度");
            }
        }
        log.info("终端额度初始化完成");
    }

    public BigDecimal balanceOf(BaseTerminal terminal) {
        if (terminal == null) {
            return BigDecimal.ZERO;
        }
        if (terminal.getBalance() == null) {
            terminal.setBalance(Defaults.INITIAL_BALANCE);
        }
        return terminal.getBalance().setScale(2, RoundingMode.HALF_UP);
    }

    public void initNewTerminal(BaseTerminal terminal) {
        if (terminal.getBalance() == null) {
            terminal.setBalance(Defaults.INITIAL_BALANCE);
            terminalRepo.save(terminal);
            writeLog(terminal.getAccount(), "INIT", Defaults.INITIAL_BALANCE,
                    Defaults.INITIAL_BALANCE, "新终端初始化额度");
        }
    }

    public BaseTerminal recharge(BaseTerminal terminal, BigDecimal amount, String detail) {
        BigDecimal current = balanceOf(terminal);
        BigDecimal after = current.add(amount).setScale(2, RoundingMode.HALF_UP);
        terminal.setBalance(after);
        terminalRepo.save(terminal);
        writeLog(terminal.getAccount(), "RECHARGE", amount.setScale(2, RoundingMode.HALF_UP), after, detail);
        return terminal;
    }

    /**
     * 尝试扣费：余额充足时扣全额并返回 true；余额不足时把剩余额度清零、记录流水并返回 false。
     */
    public boolean tryCharge(BaseTerminal terminal, BigDecimal fee, String type, String detail) {
        BigDecimal current = balanceOf(terminal);
        BigDecimal normalizedFee = fee.setScale(2, RoundingMode.HALF_UP);
        if (current.compareTo(normalizedFee) >= 0) {
            BigDecimal after = current.subtract(normalizedFee).setScale(2, RoundingMode.HALF_UP);
            terminal.setBalance(after);
            terminalRepo.save(terminal);
            writeLog(terminal.getAccount(), type, normalizedFee.negate(), after, detail);
            return true;
        }
        if (current.compareTo(BigDecimal.ZERO) > 0) {
            terminal.setBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            terminalRepo.save(terminal);
            writeLog(terminal.getAccount(), type, current.negate(), terminal.getBalance(),
                    detail + "（余额耗尽）");
        }
        return false;
    }

    public List<BalanceLog> logs(String account) {
        return logRepo.findByAccountOrderByCreatedAtDescIdDesc(account);
    }

    public List<BalanceLog> allLogs() {
        return logRepo.findAllByOrderByCreatedAtDescIdDesc();
    }

    private void writeLog(String account, String type, BigDecimal amount, BigDecimal balanceAfter, String detail) {
        BalanceLog item = new BalanceLog();
        item.setAccount(account);
        item.setType(type);
        item.setAmount(amount);
        item.setBalanceAfter(balanceAfter);
        item.setDetail(detail);
        item.setCreatedAt(LocalDateTime.now());
        logRepo.save(item);
    }
}
