package com.jtrs.terminal.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jtrs.terminal.domain.AlarmLog;
import com.jtrs.terminal.dto.AlarmView;
import com.jtrs.terminal.repo.AlarmLogRepository;

/** 系统告警日志：记录 / 查询 / 清空，保留最近 60 条。 */
@Service
public class AlarmService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int LIMIT = 60;

    private final AlarmLogRepository repo;

    public AlarmService(AlarmLogRepository repo) {
        this.repo = repo;
    }

    public List<AlarmView> list() {
        List<AlarmView> views = new ArrayList<>();
        for (AlarmLog item : repo.findAllByOrderByTimeDescIdDesc()) {
            views.add(view(item));
        }
        return views;
    }

    @Transactional
    public void clear() {
        repo.deleteAll();
    }

    /** 追加一条告警；级别取 error / warn / info */
    @Transactional
    public void push(String code, String level, String message) {
        AlarmLog item = new AlarmLog();
        item.setTime(LocalDateTime.now());
        item.setCode(code);
        item.setLevel(level);
        item.setMessage(message);
        repo.save(item);
        trim();
    }

    private void trim() {
        List<AlarmLog> items = repo.findAllByOrderByTimeDescIdDesc();
        for (int index = LIMIT; index < items.size(); index++) {
            repo.delete(items.get(index));
        }
    }

    private AlarmView view(AlarmLog item) {
        return new AlarmView(
                item.getId(),
                item.getTime() == null ? "" : item.getTime().format(TIME_FORMAT),
                item.getCode(),
                item.getLevel(),
                item.getMessage());
    }
}
