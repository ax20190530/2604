package com.jtrs.terminal.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.SettingItem;

public interface SettingItemRepository extends JpaRepository<SettingItem, String> {
}
