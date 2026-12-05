package com.farmshift.backendFarmShift.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Thêm các cột bán hàng (phiếu cân, lứa nuôi, biến động đàn) cho DB cũ vì ddl-auto=none không tự thêm.
 * Chạy trước các runner khác (SalesInvoiceCodeMigration đọc bảng sales_orders).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class SalesOrderSchemaUpgrade implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS weight_slip_url varchar(500)");
        jdbc.execute("ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS payment_method varchar(100)");
        jdbc.execute("ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS cycle_id bigint REFERENCES farming_cycles(id)");
        jdbc.execute("ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS movement_id bigint UNIQUE REFERENCES flock_movements(id)");
        jdbc.execute("ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS flock_id bigint REFERENCES flocks(id)");
        jdbc.execute("ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS male_quantity integer");
        jdbc.execute("ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS female_quantity integer");
        jdbc.execute("ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS items jsonb");
        Integer weightScale = jdbc.query("SELECT numeric_scale FROM information_schema.columns "
                + "WHERE LOWER(table_schema) = COALESCE(LOWER(CURRENT_SCHEMA()), 'public') "
                + "AND LOWER(table_name) = 'sales_orders' AND LOWER(column_name) = 'total_weight' LIMIT 1",
                rs -> rs.next() ? rs.getInt(1) : null);
        if (weightScale == null || weightScale < 3) {
            jdbc.execute("ALTER TABLE sales_orders ALTER COLUMN total_weight TYPE numeric(19,3)");
        }
        jdbc.execute("ALTER TABLE flock_movements ADD COLUMN IF NOT EXISTS sales_order_id varchar(80)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_flock_movements_sales_order ON flock_movements(sales_order_id)");
    }
}
