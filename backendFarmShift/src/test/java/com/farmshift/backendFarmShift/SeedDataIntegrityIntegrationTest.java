package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.dto.request.DailyTaskConfirmRequest;
import com.farmshift.backendFarmShift.dto.request.SalesOrderRequest;
import com.farmshift.backendFarmShift.dto.response.BarnDayPlan;
import com.farmshift.backendFarmShift.entity.ProgramStepCategory;
import com.farmshift.backendFarmShift.entity.SalesOrderLine;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.repository.SalesOrderRepository;
import com.farmshift.backendFarmShift.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Load the actual shipped SQL, then exercise real services and persistent stock/finance relationships. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:farmshift_seed_rebuild;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "ai-service.autostart.enabled=false"
})
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SeedDataIntegrityIntegrationTest {
    private static final LocalDate START = LocalDate.of(2026, 9, 1);
    private static final String OWNER = "admin@farmshift.com";
    @Autowired JdbcTemplate jdbc;
    @Autowired CycleService cycles;
    @Autowired DailyPlanService daily;
    @Autowired DebtService debts;
    @Autowired ReportService reports;
    @Autowired SalesOrderService sales;
    @Autowired SalesOrderRepository orders;
    LocalDate snapshot;

    @BeforeEach
    void loadActualSeedInAnIsolatedDatabase() throws Exception {
        String sql = Files.readString(Path.of("..", "docs", "insert_data.txt"), StandardCharsets.UTF_8);
        var date = Pattern.compile("SEED_AS_OF=(\\d{4}-\\d{2}-\\d{2})").matcher(sql);
        assertTrue(date.find());
        snapshot = LocalDate.parse(date.group(1));
        var reset = Pattern.compile("TRUNCATE TABLE ([a-z_, ]+) RESTART IDENTITY CASCADE;").matcher(sql);
        assertTrue(reset.find());
        List<String> tables = Arrays.stream(reset.group(1).split(",")).map(String::strip).toList();
        assertEquals(55, new HashSet<>(tables).size());
        // This fixture uses its own DB. H2 identity restart is DDL and must never commit into the shared suite DB.
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        try {
            for (String table : tables) jdbc.execute("DELETE FROM " + table);
        } finally {
            jdbc.execute("SET REFERENTIAL_INTEGRITY TRUE");
        }
        List<String> statements = extractInserts(sql);
        assertTrue(statements.size() > 35);
        for (String statement : statements) jdbc.execute(statement);
        var identities = Pattern.compile("pg_get_serial_sequence\\('([a-z_]+)', 'id'\\)").matcher(sql);
        while (identities.find()) {
            String table = identities.group(1);
            Long next = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 1 FROM " + table, Long.class);
            jdbc.execute("ALTER TABLE " + table + " ALTER COLUMN id RESTART WITH " + next);
        }
    }

    @Test
    void structuresAgesProgramsAndBalancesMatchTheNewScenario() {
        assertEquals(List.of("Khu Gà Mía", "Khu Gà Ta"), jdbc.queryForList("SELECT name FROM farm_areas ORDER BY id", String.class));
        assertEquals(List.of(2L, 3L), jdbc.queryForList("SELECT COUNT(*) FROM barns GROUP BY area_id ORDER BY area_id", Long.class));
        assertEquals(List.of(790, 1000, 1000, 0, 0), jdbc.queryForList("SELECT current_quantity FROM barns ORDER BY id", Integer.class));
        List<Integer> ages = jdbc.query("SELECT hatch_date FROM farming_cycles WHERE status='ACTIVE'", (rs, i) ->
                Math.toIntExact(ChronoUnit.DAYS.between(rs.getDate(1).toLocalDate(), snapshot)) + 1).stream().sorted().toList();
        assertEquals(List.of(1, 4, 90), ages);
        assertEquals(1, count("SELECT COUNT(*) FROM farming_cycles WHERE status='CLOSED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM warehouse_categories WHERE is_general=TRUE"));
        assertEquals(5, count("SELECT COUNT(DISTINCT sort_order) FROM warehouse_categories"));
        assertEquals(7, count("SELECT COUNT(*) FROM accounts"));
        assertEquals(5, count("SELECT COUNT(*) FROM accounts WHERE role_id=3"));
        assertEquals(8, count("SELECT COUNT(*) FROM flocks"));
        assertEquals(8, count("SELECT COUNT(*) FROM purchase_invoices WHERE flock_id IS NOT NULL"));
        assertTrue(new BCryptPasswordEncoder().matches("FarmShift@123", jdbc.queryForObject("SELECT password FROM accounts WHERE id=1", String.class)));
        assertEquals(0, count("SELECT COUNT(*) FROM accounts WHERE role_id=3 AND notify_debt_overdue=TRUE"));
        assertEquals(0, count("SELECT COUNT(*) FROM ai_interaction_logs"));
        assertEquals(0, count("SELECT COUNT(*) FROM otp_tokens"));
        assertEquals(0, count("SELECT COUNT(*) FROM push_subscriptions"));
        assertEquals(0, count("SELECT COUNT(*) FROM barn_cameras"));
        assertEquals(7, count("SELECT COUNT(*) FROM iot_activation_events"));
        assertEquals(0, count("SELECT COUNT(*) FROM farming_program_steps WHERE category='VACCINE' AND quantity IS NOT NULL"));
        assertEquals(16, count("SELECT COUNT(*) FROM farming_program_steps WHERE category='VACCINE'"));
        assertEquals(0, count("SELECT COUNT(*) FROM daily_task_logs WHERE category='VACCINE'"));
        assertEquals(10, count("SELECT COUNT(*) FROM farming_program_steps WHERE category='DRINKING_MEDICINE' AND quantity IS NULL"));
        assertEquals(List.of(4,3,2), jdbc.queryForList("SELECT meals_per_day FROM farming_program_steps WHERE program_id=1 AND category='FEED' ORDER BY day_from", Integer.class));
        assertEquals(List.of(new BigDecimal("30.000"),new BigDecimal("100.000"),new BigDecimal("130.000")),
                jdbc.queryForList("SELECT bags_per_1000_birds FROM farming_program_steps WHERE program_id=1 AND category='FEED' ORDER BY day_from", BigDecimal.class));
        assertAllBalances();
        var report = reports.getSummary(START, snapshot);
        assertEquals(3, report.salesReport().orderCount());
        assertEquals(1, report.purchasesReport().cancelledCount());
        assertEquals(1, report.farmSummary().closedCycles());
        assertTrue(report.internalStockReport().voucherCount() >= 34);
        var debt = debts.getDebtSummary();
        assertEquals(0, debt.totalCustomerReceivable().compareTo(decimal("SELECT SUM(debt) FROM customer_contacts")));
        assertTrue(debt.totalSupplierPayable() > 0);
        assertTrue(cycles.detail(1L, true).metrics().fcr().signum() > 0);
        assertNull(cycles.detail(1L, false).finance());
    }

    @Test
    void realDailyPlansRecognizeHistoryAndKeepUnknownDosesPending() {
        for (int age : List.of(1,7,16,30,31,45,60,61,70,85,89,90)) {
            LocalDate day = snapshot.minusDays(90L-age);
            BarnDayPlan plan = daily.barn(1L, day, true);
            for (BarnDayPlan.Task task : plan.tasks()) {
                if (task.done() == null) continue;
                if (task.category() == ProgramStepCategory.FEED || task.category() == ProgramStepCategory.DRINKING_MEDICINE) {
                    assertNotNull(task.plannedQuantity(), task.key());
                    assertEquals(0, task.done().actualQuantity().compareTo(task.plannedQuantity()), day+" "+task.key());
                }
            }
            int expectedDone = count("SELECT COUNT(*) FROM daily_task_logs WHERE cycle_id=1 AND task_date=DATE '"+day+"'");
            assertEquals(expectedDone, plan.tasks().stream().filter(t -> t.done()!=null).count(), day.toString());
        }
        BarnDayPlan old = daily.barn(1L, snapshot, true);
        assertEquals(2, old.tasks().stream().filter(t -> t.category()==ProgramStepCategory.FEED).count());
        assertTrue(old.tasks().stream().anyMatch(t -> t.name().contains("Sâm") && t.plannedQuantity()==null && t.done()==null));
        BarnDayPlan day3 = daily.barn(2L, snapshot.minusDays(1), true);
        var vaccine = day3.tasks().stream().filter(t -> t.category()==ProgramStepCategory.VACCINE).findFirst().orElseThrow();
        assertNull(vaccine.plannedQuantity());
        assertNull(vaccine.done());
        assertThrows(BadRequestException.class, () -> daily.confirm(2L,
                new DailyTaskConfirmRequest(day3.date(), vaccine.key(), null, null), OWNER, true));
        for (long cid : List.of(2L,3L)) {
            var plan = daily.barn(cid, snapshot, true);
            assertEquals(4, plan.tasks().stream().filter(t -> t.category()==ProgramStepCategory.FEED).count());
            assertEquals(1, plan.tasks().stream().filter(t -> t.category()==ProgramStepCategory.FEED && t.done()!=null).count());
            var broth = plan.tasks().stream().filter(t -> t.category()==ProgramStepCategory.DRINKING_MEDICINE).findFirst().orElseThrow();
            assertEquals(0, new BigDecimal("0.500").compareTo(broth.plannedQuantity()));
        }
        assertEquals(Set.of(1L,2L), daily.farm(snapshot,false,"nam.tran@farmshift.com").stream().map(BarnDayPlan::cycleId).collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.of(3L), daily.farm(snapshot,false,"hoa.do@farmshift.com").stream().map(BarnDayPlan::cycleId).collect(java.util.stream.Collectors.toSet()));
        for (String worker : List.of("nam.tran@farmshift.com","hoa.do@farmshift.com")) {
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM daily_task_logs WHERE done_by=?",Integer.class,worker)>0);
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM work_tasks w JOIN accounts a ON a.id=w.assignee_id WHERE a.email=?",Integer.class,worker)>0);
        }
        assertEquals(Set.of(1L), daily.farm(snapshot,false,"tuan.nguyen@farmshift.com").stream().map(BarnDayPlan::cycleId).collect(java.util.stream.Collectors.toSet()));
        assertTrue(daily.farm(snapshot,false,"binh.le@farmshift.com").stream().allMatch(p -> p.barnId()==3L));
        for (var plan : daily.farm(snapshot,false,"tuan.nguyen@farmshift.com")) {
            assertNull(plan.doneCost());
            assertTrue(plan.tasks().stream().allMatch(t -> t.done()==null || t.done().cost()==null));
        }
    }

    @Test
    void seedFeedCanBeUndoneAndConfirmedWithExactStockAndOpenedValueRestored() {
        var before = daily.barn(3L,snapshot,true);
        var task = before.tasks().stream().filter(t -> t.category()==ProgramStepCategory.FEED && t.meal()==1).findFirst().orElseThrow();
        Map<String,BigDecimal> stock = stockSnapshot();
        BigDecimal kg = decimal("SELECT remaining_kg FROM cycle_opened_feeds WHERE cycle_id=3 AND product_id=1");
        BigDecimal value = decimal("SELECT remaining_value FROM cycle_opened_feeds WHERE cycle_id=3 AND product_id=1");
        BigDecimal cost = task.done().cost();
        daily.undo(3L,snapshot,task.key(),OWNER,true,true);
        assertEquals(0, count("SELECT COUNT(*) FROM feed_records WHERE cycle_id=3"));
        assertEquals(0, decimal("SELECT remaining_kg FROM cycle_opened_feeds WHERE cycle_id=3 AND product_id=1").signum());
        daily.confirm(3L,new DailyTaskConfirmRequest(snapshot,task.key(),null,"Xác nhận lại sau đối soát seed"),OWNER,true);
        assertEquals(stock,stockSnapshot());
        assertEquals(0,kg.compareTo(decimal("SELECT remaining_kg FROM cycle_opened_feeds WHERE cycle_id=3 AND product_id=1")));
        assertEquals(0,value.compareTo(decimal("SELECT remaining_value FROM cycle_opened_feeds WHERE cycle_id=3 AND product_id=1")));
        var after = daily.barn(3L,snapshot,true).tasks().stream().filter(t -> t.key().equals(task.key())).findFirst().orElseThrow();
        assertEquals(0,cost.compareTo(after.done().cost()));
        assertAllBalances();
    }

    @Test
    void seedSalesJsonLinesCanBeRepricedWithoutLosingAnyHarvestAllocation() {
        var order = orders.findById("SEED-MIA-PARTIAL").orElseThrow();
        assertEquals(2,order.getItems().size());
        assertNotEquals(order.getItems().get(0).unitPrice(),order.getItems().get(1).unitPrice());
        List<Integer> before = jdbc.queryForList("SELECT quantity FROM flocks WHERE cycle_id=1 ORDER BY id",Integer.class);
        var items = order.getItems().stream().map(l -> new SalesOrderLine(l.flockId(),l.flockName(),l.quantity(),l.totalWeight(),
                l.unitPrice().add(new BigDecimal("1000")),l.maleQuantity(),l.femaleQuantity())).toList();
        var request = new SalesOrderRequest(order.getId(),order.getDate(),order.getCustomer(),order.getPhone(),order.getAddress(),
                order.getFlock(),order.getQuantity(),order.getTotalWeight(),order.getUnitPrice(),"DEBT",null,order.getNote(),null,
                order.getPaymentMethod(),1L,null,order.getMaleQuantity(),order.getFemaleQuantity(),items);
        sales.update(order.getId(),request);
        assertEquals(before,jdbc.queryForList("SELECT quantity FROM flocks WHERE cycle_id=1 ORDER BY id",Integer.class));
        assertEquals(2,count("SELECT COUNT(*) FROM flock_movements WHERE sales_order_id='SEED-MIA-PARTIAL'"));
        assertAllBalances();
    }

    private void assertAllBalances() {
        assertEquals(0,count("SELECT COUNT(*) FROM inventory_items WHERE stock<0"));
        // Every lot: received or transferred in - daily use - completed internal out = remaining stock.
        String lotBalance = """
            SELECT COUNT(*) FROM inventory_items i WHERE ABS(i.stock - (
              COALESCE((SELECT p.quantity FROM purchase_invoice_items p WHERE p.id=i.purchase_invoice_item_id),0)
              + COALESCE((SELECT SUM(v.quantity) FROM internal_stock_voucher_items v JOIN internal_stock_vouchers h ON h.id=v.voucher_id WHERE v.target_inventory_item_id=i.id AND h.status='COMPLETED'),0)
              - COALESCE((SELECT SUM(a.quantity) FROM daily_stock_allocations a WHERE a.inventory_item_id=i.id),0)
              - COALESCE((SELECT SUM(v.quantity) FROM internal_stock_voucher_items v JOIN internal_stock_vouchers h ON h.id=v.voucher_id WHERE v.source_inventory_item_id=i.id AND h.status='COMPLETED'),0)
            )) > 0.000001
            """;
        assertEquals(0,count(lotBalance));
        assertEquals(0,count("SELECT COUNT(*) FROM flocks f WHERE f.quantity<>(SELECT SUM(CASE WHEN m.type IN ('IMPORT','TRANSFER_IN') THEN m.quantity ELSE -m.quantity END) FROM flock_movements m WHERE m.flock_id=f.id)"));
        assertEquals(0,count("SELECT COUNT(*) FROM customer_contacts c WHERE c.debt<>COALESCE((SELECT SUM(s.total_amount-s.paid_amount) FROM sales_orders s WHERE s.customer_id=c.id),0) OR c.total_bought<>COALESCE((SELECT SUM(s.total_amount) FROM sales_orders s WHERE s.customer_id=c.id),0)"));
        assertEquals(0,count("SELECT COUNT(*) FROM purchase_invoices p WHERE p.paid_amount<>COALESCE((SELECT SUM(t.amount) FROM purchase_payments t WHERE t.invoice_id=p.id),0)"));
        assertEquals(0,count("SELECT COUNT(*) FROM sales_orders s WHERE s.quantity<>(SELECT SUM(m.quantity) FROM flock_movements m WHERE m.sales_order_id=s.id) OR s.total_weight<>(SELECT SUM(m.weight_kg) FROM flock_movements m WHERE m.sales_order_id=s.id)"));
        for (long cid : List.of(1L,2L,3L)) {
            var balance = jdbc.queryForList("SELECT o.remaining_kg,o.remaining_value,COALESCE(SUM(d.opened_bags_kg-d.actual_quantity),0) AS kg,COALESCE(SUM(d.opened_bags_cost-d.cost),0) AS val FROM cycle_opened_feeds o LEFT JOIN inventory_items i ON i.product_id=o.product_id LEFT JOIN daily_task_logs d ON d.inventory_item_id=i.id AND d.cycle_id=o.cycle_id AND d.category='FEED' WHERE o.cycle_id=? GROUP BY o.id,o.remaining_kg,o.remaining_value",cid);
            for (var row : balance) {
                assertEquals(0,new BigDecimal(row.get("REMAINING_KG").toString()).compareTo(new BigDecimal(row.get("KG").toString())));
                assertEquals(0,new BigDecimal(row.get("REMAINING_VALUE").toString()).compareTo(new BigDecimal(row.get("VAL").toString())));
            }
        }
    }
    private int count(String sql) { return jdbc.queryForObject(sql,Integer.class); }
    private BigDecimal decimal(String sql) { return jdbc.queryForObject(sql,BigDecimal.class); }
    private Map<String,BigDecimal> stockSnapshot() {
        Map<String,BigDecimal> result = new TreeMap<>();
        jdbc.query("SELECT id,stock FROM inventory_items",rs -> { result.put(rs.getString(1),rs.getBigDecimal(2)); });
        return result;
    }
    private static List<String> extractInserts(String sql) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean collecting = false;
        for (String line : sql.split("\\R")) {
            if (line.stripLeading().startsWith("INSERT INTO ")) { collecting=true; current.setLength(0); }
            if (collecting) {
                current.append(line).append('\n');
                if (line.stripTrailing().endsWith(";")) { statements.add(current.toString()); collecting=false; }
            }
        }
        assertFalse(collecting,"Incomplete INSERT statement");
        return statements;
    }
}
