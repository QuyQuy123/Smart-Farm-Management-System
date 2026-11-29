package com.farmshift.backendFarmShift.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Keep warehouse identity and stock intact while adding a sole default and display order. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class WarehousePreferencesSchemaUpgrade implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        jdbc.execute("ALTER TABLE warehouse_categories ADD COLUMN IF NOT EXISTS deleted boolean NOT NULL DEFAULT FALSE");
        jdbc.execute("ALTER TABLE warehouse_categories ADD COLUMN IF NOT EXISTS is_general boolean");
        jdbc.execute("ALTER TABLE warehouse_categories ADD COLUMN IF NOT EXISTS sort_order integer NOT NULL DEFAULT 0");
        // Nullable UNIQUE allows many ordinary warehouses and at most one TRUE on PostgreSQL and H2.
        jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_warehouse_general ON warehouse_categories(is_general)");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM warehouse_categories WHERE is_general = TRUE AND deleted = FALSE", Long.class) > 0) return;
        var existing = jdbc.queryForList("SELECT id FROM warehouse_categories WHERE deleted = FALSE AND (name_key = 'kho tổng' OR (area_id IS NULL AND kind IS NULL)) ORDER BY CASE WHEN name_key = 'kho tổng' THEN 0 ELSE 1 END, created_at, id", Long.class);
        if (!existing.isEmpty()) {
            jdbc.update("UPDATE warehouse_categories SET is_general = TRUE WHERE id = ?", existing.getFirst());
        } else {
            var now = java.sql.Timestamp.valueOf(java.time.LocalDateTime.now(com.farmshift.backendFarmShift.service.CycleService.VN_ZONE));
            jdbc.update("INSERT INTO warehouse_categories(name, name_key, description, is_general, sort_order, deleted, created_at, updated_at) VALUES (?, ?, ?, TRUE, 0, FALSE, ?, ?)",
                    "Kho tổng", "kho tổng", "Kho nhận hàng mặc định khi chưa chọn kho đích", now, now);
        }
    }
}
