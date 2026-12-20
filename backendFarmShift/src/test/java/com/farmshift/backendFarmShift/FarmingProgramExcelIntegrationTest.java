package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.CycleService;
import com.farmshift.backendFarmShift.service.DailyPlanService;
import com.farmshift.backendFarmShift.service.FarmingProgramExcelService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@WithMockUser(username = "owner@farm.test", authorities = "ROLE_FARM_OWNER")
class FarmingProgramExcelIntegrationTest {

    @Test
    void templateSeparatesCareTechniquesAndStillAcceptsLegacySheetLayouts() throws Exception {
        byte[] template = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(6);
            assertThat(wb.getSheet("KiThuatChamSoc").getLastRowNum()).isEqualTo(2);
            assertThat(wb.getSheet("LichVacXin").getLastRowNum()).isEqualTo(8);
            assertThat(wb.getSheet("ThuThuatChamSoc")).isNull();
            wb.setSheetName(wb.getSheetIndex("KiThuatChamSoc"), "ThuThuatChamSoc");
            var out = new ByteArrayOutputStream();
            wb.write(out);
            mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "legacy-care.xlsx", XLSX_MIME, out.toByteArray())).param("mode", "preview"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.preview.steps[?(@.category == 'CARE_PROCEDURE')]", org.hamcrest.Matchers.hasSize(2)));
            var vaccine = wb.getSheet("LichVacXin");
            for (int i = 1; i <= 2; i++) {
                var source = wb.getSheet("ThuThuatChamSoc").getRow(i);
                var target = vaccine.createRow(8 + i);
                for (var cell : source) {
                    var copy = target.createCell(cell.getColumnIndex());
                    if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) copy.setCellValue(cell.getNumericCellValue());
                    else if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING) copy.setCellValue(cell.getStringCellValue());
                }
            }
            wb.removeSheetAt(wb.getSheetIndex("ThuThuatChamSoc"));
            out.reset();
            wb.write(out);
            mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "legacy-five.xlsx", XLSX_MIME, out.toByteArray())).param("mode", "preview"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.preview.steps[?(@.category == 'CARE_PROCEDURE')]", org.hamcrest.Matchers.hasSize(2)));
        }
    }

    @Test
    void duplicateNamesAreRejectedWithRenameInstructionsInBothImportStages() throws Exception {
        byte[] template = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();
        mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "first.xlsx", XLSX_MIME, template)).param("mode", "commit"))
                .andExpect(status().isCreated());
        long before = programRepository.count();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            String name = wb.getSheet(FarmingProgramExcelService.SHEET_INFO).getRow(1).getCell(0).getStringCellValue();
            for (String candidate : List.of(name, "  " + name.toUpperCase(java.util.Locale.ROOT).replace(" ", "   ") + "  ")) {
                wb.getSheet(FarmingProgramExcelService.SHEET_INFO).getRow(1).getCell(0).setCellValue(candidate);
                var out = new ByteArrayOutputStream();
                wb.write(out);
                for (String mode : List.of("preview", "commit")) {
                    mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "duplicate.xlsx", XLSX_MIME, out.toByteArray())).param("mode", mode))
                            .andExpect(status().isUnprocessableEntity())
                            .andExpect(jsonPath("$.data.valid").value(false))
                            .andExpect(jsonPath("$.data.errors[0].sheet").value("ThongTinChung"))
                            .andExpect(jsonPath("$.data.errors[0].row").value(2))
                            .andExpect(jsonPath("$.data.errors[0].column").value("TenChuongTrinh"))
                            .andExpect(jsonPath("$.data.errors[0].message").value(org.hamcrest.Matchers.containsString("đã tồn tại trong hệ thống")))
                            .andExpect(jsonPath("$.data.errors[0].message").value(org.hamcrest.Matchers.containsString("sửa ô TenChuongTrinh trong sheet ThongTinChung")));
                    assertThat(programRepository.count()).isEqualTo(before);
                }
            }
            wb.getSheet(FarmingProgramExcelService.SHEET_INFO).getRow(1).getCell(0).setCellValue(name + " bản mới");
            var out = new ByteArrayOutputStream();
            wb.write(out);
            mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "renamed.xlsx", XLSX_MIME, out.toByteArray())).param("mode", "commit"))
                    .andExpect(status().isCreated());
            assertThat(programRepository.count()).isEqualTo(before + 1);
        }
    }

    @Test
    void negativeEndDayReportsOneActionableErrorAtTheOriginalSheetAndColumn() throws Exception {
        byte[] template = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();
        long before = programRepository.count();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            wb.getSheet(FarmingProgramExcelService.SHEET_FEED).getRow(1).getCell(1).setCellValue(-30);
            var out = new ByteArrayOutputStream();
            wb.write(out);
            for (String mode : List.of("preview", "commit")) {
                mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "negative-day.xlsx", XLSX_MIME, out.toByteArray())).param("mode", mode))
                        .andExpect(status().isUnprocessableEntity())
                        .andExpect(jsonPath("$.data.errors.length()").value(1))
                        .andExpect(jsonPath("$.data.errors[0].sheet").value("CamDinhMuc"))
                        .andExpect(jsonPath("$.data.errors[0].row").value(2))
                        .andExpect(jsonPath("$.data.errors[0].column").value("DenNgay"))
                        .andExpect(jsonPath("$.data.errors[0].message").value("Ngày bắt đầu (1) phải nhỏ hơn hoặc bằng ngày kết thúc (-30)."));
                assertThat(programRepository.count()).isEqualTo(before);
            }
        }
    }

    @Test
    void rejectsInvalidCellsWithExactLocationsInBothPreviewAndCommitWithoutSaving() throws Exception {
        byte[] template = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();
        long before = programRepository.count();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            wb.getSheet(FarmingProgramExcelService.SHEET_INFO).createRow(2).createCell(0).setCellValue("Chương trình bị bỏ sót");
            var feed = wb.getSheet(FarmingProgramExcelService.SHEET_FEED);
            feed.getRow(1).getCell(4).setCellFormula("1/0");
            feed.getRow(2).getCell(6).setCellValue(true);
            var dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(wb.createDataFormat().getFormat("dd/mm/yyyy"));
            feed.getRow(3).getCell(0).setCellStyle(dateStyle);
            wb.getSheet(FarmingProgramExcelService.SHEET_MEDICINE).getRow(1).createCell(9).setCellValue("Sai vị trí cột");
            wb.getSheet(FarmingProgramExcelService.SHEET_DRINKING).getRow(1).getCell(2).setCellErrorValue(org.apache.poi.ss.usermodel.FormulaError.VALUE.getCode());
            var out = new ByteArrayOutputStream();
            wb.write(out);
            for (String mode : List.of("preview", "commit")) {
                var file = new MockMultipartFile("file", "invalid.xlsx", XLSX_MIME, out.toByteArray());
                mvc.perform(multipart(API + "/import-excel").file(file).param("mode", mode))
                        .andExpect(status().isUnprocessableEntity())
                        .andExpect(jsonPath("$.data.valid").value(false))
                        .andExpect(jsonPath("$.data.errors[?(@.sheet == 'ThongTinChung' && @.row == 3)].column").value(org.hamcrest.Matchers.contains("TenChuongTrinh")))
                        .andExpect(jsonPath("$.data.errors[?(@.sheet == 'CamDinhMuc' && @.row == 2)].column").value(org.hamcrest.Matchers.contains("DinhMuc")))
                        .andExpect(jsonPath("$.data.errors[?(@.sheet == 'CamDinhMuc' && @.row == 3)].column").value(org.hamcrest.Matchers.contains("SoCuMoiNgay")))
                        .andExpect(jsonPath("$.data.errors[?(@.sheet == 'CamDinhMuc' && @.row == 4)].column").value(org.hamcrest.Matchers.contains("TuNgay")))
                        .andExpect(jsonPath("$.data.errors[?(@.sheet == 'ThuocTron' && @.row == 2)].column").value(org.hamcrest.Matchers.contains("J")));
                assertThat(programRepository.count()).isEqualTo(before);
            }
        }
    }

    @Test
    void reportsDosesRoundedToZeroAtTheirOwnCellsAndDoesNotSave() throws Exception {
        byte[] template = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();
        long before = programRepository.count();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            wb.getSheet(FarmingProgramExcelService.SHEET_DRINKING).getRow(1).getCell(4).setCellValue(0.0001);
            wb.getSheet(FarmingProgramExcelService.SHEET_MEDICINE).getRow(1).getCell(4).setCellValue(0.0001);
            wb.getSheet(FarmingProgramExcelService.SHEET_VACCINE).getRow(1).getCell(5).setCellValue(0.0001);
            var out = new ByteArrayOutputStream();
            wb.write(out);
            mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "small.xlsx", XLSX_MIME, out.toByteArray())).param("mode", "commit"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.data.errors[?(@.column == 'LieuLuong')]").value(org.hamcrest.Matchers.hasSize(3)));
            assertThat(programRepository.count()).isEqualTo(before);
        }
    }

    @Test
    void rejectsTinyBagWeightsAndExtremeNumericTextAtTheCorrectField() throws Exception {
        byte[] template = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            var feed = wb.getSheet(FarmingProgramExcelService.SHEET_FEED);
            feed.getRow(1).getCell(5).setCellValue(0.0001);
            var out = new ByteArrayOutputStream();
            wb.write(out);
            mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "tiny.xlsx", XLSX_MIME, out.toByteArray())).param("mode", "preview"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.data.errors[?(@.row == 2)].column").value(org.hamcrest.Matchers.contains("TrongLuongBaoKg")));
            feed.getRow(1).getCell(5).setCellValue(25);
            feed.getRow(1).getCell(4).setCellValue("1E+1000000");
            out.reset();
            wb.write(out);
            mvc.perform(multipart(API + "/import-excel").file(new MockMultipartFile("file", "large.xlsx", XLSX_MIME, out.toByteArray())).param("mode", "commit"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.data.errors[?(@.row == 2)].column").value(org.hamcrest.Matchers.contains("DinhMuc")));
        }
    }

    private static final String API = "/api/farming-programs";
    private static final String XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired FarmingProgramRepository programRepository;
    @Autowired FarmAreaRepository areaRepository;
    @Autowired BarnRepository barnRepository;
    @Autowired FarmingCycleRepository cycleRepository;
    @Autowired FlockRepository flockRepository;
    @Autowired WarehouseCategoryRepository warehouseRepository;
    @Autowired ProductCategoryRepository productRepository;
    @Autowired MeasurementUnitRepository unitRepository;
    @Autowired InventoryItemRepository inventoryRepository;
    @Autowired CycleExpenseRepository expenseRepository;
    @Autowired DailyPlanService dailyPlanService;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Autowired com.farmshift.backendFarmShift.config.FarmingProgramUpgradeSchemaRunner schemaRunner;
    @Autowired com.farmshift.backendFarmShift.config.DailyStockAllocationSchemaUpgrade stockSchemaRunner;

    @Test
    void templatePreviewCommitAndExportRoundTripWorks() throws Exception {
        // 1. Download template
        byte[] templateBytes = mvc.perform(get(API + "/excel-template"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", XLSX_MIME))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(templateBytes.length).isGreaterThan(1000);
        assertThat(templateBytes[0]).isEqualTo((byte) 0x50);
        assertThat(templateBytes[1]).isEqualTo((byte) 0x4B);

        // 2. Preview import (must NOT persist)
        MockMultipartFile file = new MockMultipartFile("file", "mau-90-ngay.xlsx", XLSX_MIME, templateBytes);
        mvc.perform(multipart(API + "/import-excel").file(file).param("mode", "preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.mode").value("preview"))
                .andExpect(jsonPath("$.data.savedProgram").doesNotExist())
                .andExpect(jsonPath("$.data.preview.durationDays").value(90))
                .andExpect(jsonPath("$.data.preview.steps[?(@.name == 'Cám mảnh')].quantity").value(25.0))
                .andExpect(jsonPath("$.data.preview.steps[?(@.name == 'Cám mảnh')].bagsPer1000Birds").value(30.0))
                .andExpect(jsonPath("$.data.preview.steps[?(@.category == 'DRINKING_MEDICINE')]", org.hamcrest.Matchers.hasSize(4)))
                .andExpect(jsonPath("$.data.preview.steps[?(@.category == 'CARE_PROCEDURE')]", org.hamcrest.Matchers.hasSize(2)));

        assertThat(programRepository.count()).isZero();

        // 3. Commit import
        String commitBody = mvc.perform(multipart(API + "/import-excel").file(file).param("mode", "commit"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.savedProgram.id").isNumber())
                .andReturn().getResponse().getContentAsString();
        long savedId = mapper.readTree(commitBody).path("data").path("savedProgram").path("id").asLong();

        // 4. Duplicate program name rejected on second import
        mvc.perform(multipart(API + "/import-excel").file(file).param("mode", "preview"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("EXCEL_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.data.errors[0].sheet").value(FarmingProgramExcelService.SHEET_INFO))
                .andExpect(jsonPath("$.data.errors[0].column").value("TenChuongTrinh"));

        // 5. Export existing program and verify round-trip preserves BAO_1000_CON & bags count
        byte[] exportedBytes = mvc.perform(get(API + "/" + savedId + "/export-excel"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(exportedBytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(6);
            assertThat(wb.getSheet(FarmingProgramExcelService.SHEET_CARE).getLastRowNum()).isEqualTo(2);
            assertThat(wb.getSheet(FarmingProgramExcelService.SHEET_VACCINE).getLastRowNum()).isEqualTo(8);
            Sheet feedSheet = wb.getSheet(FarmingProgramExcelService.SHEET_FEED);
            assertThat(feedSheet).isNotNull();
            assertThat(feedSheet.getPaneInformation().isFreezePane()).isTrue();
            assertThat(feedSheet.isDisplayGridlines()).isFalse();
            assertThat(feedSheet.getRow(0).getHeightInPoints()).isEqualTo(34);
            assertThat(feedSheet.getRow(1).getCell(2).getCellStyle().getWrapText()).isTrue();
            assertThat(feedSheet.getColumnWidth(2)).isGreaterThanOrEqualTo(16 * 256);
            assertThat(feedSheet.getPrintSetup().getFitWidth()).isEqualTo((short) 1);
            assertThat(feedSheet.getRow(1).getCell(3).getStringCellValue()).isEqualTo("BAO_1000_CON");
            assertThat(feedSheet.getRow(1).getCell(4).getNumericCellValue()).isEqualTo(30.0);
            assertThat(feedSheet.getRow(2).getCell(4).getNumericCellValue()).isEqualTo(100.0);
            assertThat(feedSheet.getRow(3).getCell(4).getNumericCellValue()).isEqualTo(130.0);

            // Rename and re-import exported workbook
            wb.getSheet(FarmingProgramExcelService.SHEET_INFO).getRow(1).getCell(0).setCellValue("Gà ta 90 ngày bản sao");
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            MockMultipartFile reimport = new MockMultipartFile("file", "reimport.xlsx", XLSX_MIME, baos.toByteArray());
            mvc.perform(multipart(API + "/import-excel").file(reimport).param("mode", "commit"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.savedProgram.name").value("Gà ta 90 ngày bản sao"))
                    .andExpect(jsonPath("$.data.savedProgram.steps[?(@.category == 'CARE_PROCEDURE')]", org.hamcrest.Matchers.hasSize(2)));
        }
        var programIds = programRepository.findAll().stream().map(FarmingProgram::getId).toList();
        assertThat(programIds).hasSize(2);
        byte[] archive = mvc.perform(get(API + "/export-excel").param("ids", programIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","))))
                .andExpect(status().isOk()).andExpect(header().string("Content-Type", "application/zip"))
                .andReturn().getResponse().getContentAsByteArray();
        int count = 0;
        try (var zip = new java.util.zip.ZipInputStream(new ByteArrayInputStream(archive))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                assertThat(entry.getName()).endsWith(".xlsx");
                try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(zip.readAllBytes()))) {
                    assertThat(workbook.getNumberOfSheets()).isEqualTo(6);
                    assertThat(workbook.getSheet(FarmingProgramExcelService.SHEET_CARE).getLastRowNum()).isEqualTo(2);
                }
                count++;
            }
        }
        assertThat(count).isEqualTo(2);
        mvc.perform(get(API + "/export-excel").param("ids", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get(API + "/export-excel").param("ids", "999999999")).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsSpoofedExtensionBadMagicBytesBadHeadersAndInvalidContent() throws Exception {
        // 1. Plain text file with .txt extension
        MockMultipartFile txt = new MockMultipartFile("file", "fake.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart(API + "/import-excel").file(txt).param("mode", "preview"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.data.errors[0].sheet").value("File"));

        // 2. Spoofed .xlsx extension with non-ZIP magic bytes
        MockMultipartFile spoofed = new MockMultipartFile("file", "spoofed.xlsx", XLSX_MIME, "not a real xlsx".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart(API + "/import-excel").file(spoofed).param("mode", "preview"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.data.errors[0].sheet").value("File"))
                .andExpect(jsonPath("$.data.errors[0].message").value(org.hamcrest.Matchers.containsString("ZIP/OOXML")));

        // 3. Real .xlsx with missing/wrong sheet header
        byte[] templateBytes = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(templateBytes))) {
            wb.getSheet(FarmingProgramExcelService.SHEET_FEED).getRow(0).getCell(2).setCellValue("SaiTieuDe");
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            MockMultipartFile badHeader = new MockMultipartFile("file", "bad-header.xlsx", XLSX_MIME, baos.toByteArray());
            mvc.perform(multipart(API + "/import-excel").file(badHeader).param("mode", "preview"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.data.errors[0].sheet").value(FarmingProgramExcelService.SHEET_FEED))
                    .andExpect(jsonPath("$.data.errors[0].row").value(1))
                    .andExpect(jsonPath("$.data.errors[0].column").value("TenCam"));
        }

        // 4. Content errors: dayTo > durationDays, invalid drinking unit, and >200-char drinking medicine name
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(templateBytes))) {
            wb.getSheet(FarmingProgramExcelService.SHEET_FEED).getRow(3).getCell(1).setCellValue(120); // exceeds 90
            wb.getSheet(FarmingProgramExcelService.SHEET_DRINKING).getRow(1).getCell(5).setCellValue("viên/con"); // invalid unit
            wb.getSheet(FarmingProgramExcelService.SHEET_DRINKING).getRow(2).getCell(2).setCellValue("A".repeat(205)); // >200 chars
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            MockMultipartFile badContent = new MockMultipartFile("file", "bad-content.xlsx", XLSX_MIME, baos.toByteArray());
            String resp = mvc.perform(multipart(API + "/import-excel").file(badContent).param("mode", "preview"))
                    .andExpect(status().isUnprocessableEntity())
                    .andReturn().getResponse().getContentAsString();
            JsonNode errors = mapper.readTree(resp).path("data").path("errors");
            assertThat(errors.size()).isGreaterThanOrEqualTo(3);
        }

        // 5. Invalid mode query param rejected with 400 INVALID_IMPORT_MODE
        MockMultipartFile validFile = new MockMultipartFile("file", "valid.xlsx", XLSX_MIME, templateBytes);
        mvc.perform(multipart(API + "/import-excel").file(validFile).param("mode", "bogus"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_IMPORT_MODE"));
    }

    @Test
    void evaluatesExcelFormulaCellsAndAcceptsDotThousandsDrinkingUnits() throws Exception {
        byte[] templateBytes = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(templateBytes))) {
            wb.getSheet(FarmingProgramExcelService.SHEET_INFO).getRow(1).getCell(0).setCellValue("CT Công thức Excel");
            wb.getSheet(FarmingProgramExcelService.SHEET_INFO).getRow(1).getCell(2).setCellFormula("30*3"); // 90
            wb.getSheet(FarmingProgramExcelService.SHEET_FEED).getRow(1).getCell(1).setCellFormula("1+29"); // 30
            wb.getSheet(FarmingProgramExcelService.SHEET_FEED).getRow(1).getCell(4).setCellFormula("10*3"); // 30 bags
            wb.getSheet(FarmingProgramExcelService.SHEET_DRINKING).getRow(1).getCell(4).setCellFormula("1/2"); // 0.5
            wb.getSheet(FarmingProgramExcelService.SHEET_DRINKING).getRow(1).getCell(5).setCellValue("gói/1.000 con");

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            MockMultipartFile formulaFile = new MockMultipartFile("file", "formula.xlsx", XLSX_MIME, baos.toByteArray());

            mvc.perform(multipart(API + "/import-excel").file(formulaFile).param("mode", "commit"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.valid").value(true))
                    .andExpect(jsonPath("$.data.savedProgram.durationDays").value(90))
                    .andExpect(jsonPath("$.data.savedProgram.steps[?(@.name == 'Cám mảnh')].quantity").value(25.0))
                    .andExpect(jsonPath("$.data.savedProgram.steps[?(@.name == 'Thuốc úm')].quantity").value(0.5));
        }
    }

    @Test
    void drinkingMedicineStepGeneratesDailyTaskAndDeductsFifoStock() throws Exception {
        // Setup area, barn, medicine warehouse, inventory lot with PACK unit
        FarmArea area = new FarmArea();
        area.setName("Khu Uống Thuốc");
        area.setNameKey("khu uống thuốc");
        area = areaRepository.save(area);

        WarehouseCategory medWh = new WarehouseCategory();
        medWh.setName("Kho thuốc Khu Uống Thuốc");
        medWh.setNameKey("kho thuốc khu uống thuốc");
        medWh.setKind("MEDICINE");
        medWh.setArea(area);
        medWh = warehouseRepository.save(medWh);
        area.getWarehouses().add(medWh);
        areaRepository.save(area);

        Barn barn = new Barn();
        barn.setArea(area);
        barn.setName("Chuồng 1");
        barn.setNameKey("chuồng 1");
        barn.setCapacity(2000);
        barn.setStatus(BarnStatus.ACTIVE);
        barn = barnRepository.save(barn);

        ProductCategory product = new ProductCategory();
        product.setName("Thuốc úm thảo dược");
        product.setNameKey("thuốc úm thảo dược");
        product = productRepository.save(product);

        MeasurementUnit packUnit = new MeasurementUnit();
        packUnit.setCode("GOI100G");
        packUnit.setCodeKey("goi100g");
        packUnit.setName("Gói 100g");
        packUnit.setNameKey("gói 100g");
        packUnit.setContentQuantity(BigDecimal.ONE);
        packUnit.setContentUnit(UsageUnit.PACK);
        packUnit = unitRepository.save(packUnit);

        InventoryItem lot = new InventoryItem();
        lot.setWarehouse(medWh);
        lot.setProduct(product);
        lot.setUnit(packUnit);
        lot.setStock(new BigDecimal("10.000000"));
        lot.setPrice(new BigDecimal("50000.00"));
        lot = inventoryRepository.save(lot);

        // Create program with FEED (BAGS_PER_1000_BIRDS) + DRINKING_MEDICINE (0.5 gói/1000 con)
        Map<String, Object> body = Map.of(
                "name", "CT Uống thuốc test",
                "breed", "Gà ta",
                "durationDays", 90,
                "steps", List.of(
                        Map.of("category", "FEED", "name", "Cám mảnh", "dayFrom", 1, "dayTo", 30,
                                "feedInputMode", "BAGS_PER_1000_BIRDS", "bagsPer1000Birds", 30, "bagWeightKg", 25, "mealsPerDay", 4),
                        Map.of("category", "DRINKING_MEDICINE", "name", "Thuốc úm thảo dược", "dayFrom", 1, "dayTo", 7,
                                "method", "HAND_DRINKER", "quantity", 0.5, "unit", "gói/1000 con", "inventoryItemId", lot.getId())
                )
        );
        String created = mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.steps[?(@.category == 'FEED')].quantity").value(25.0))
                .andReturn().getResponse().getContentAsString();
        long programId = mapper.readTree(created).path("data").path("id").asLong();

        LocalDate today = LocalDate.now(CycleService.VN_ZONE);
        FarmingCycle cycle = new FarmingCycle();
        cycle.setBarn(barn);
        cycle.setCycleNumber(1);
        cycle.setStartDate(today);
        cycle.setStatus(CycleStatus.ACTIVE);
        cycle = cycleRepository.save(cycle);

        Flock flock = new Flock();
        flock.setCycle(cycle);
        flock.setName("Đàn 1");
        flock.setGender(FlockGender.MIXED);
        flock.setSourceType(FlockSource.PURCHASE);
        flock.setImportDate(today);
        flock.setAgeAtImport(1);
        flock.setImportQuantity(2000);
        flock.setImportAvgWeight(new BigDecimal("0.045"));
        flock.setUnitPrice(new BigDecimal("15000.00"));
        flock.setQuantity(2000);
        flock.setStatus(FlockStatus.ACTIVE);
        flock.setProgram(programRepository.findById(programId).orElseThrow());
        flockRepository.save(flock);

        var plan = dailyPlanService.barn(cycle.getId(), today, true);
        var drinkTask = plan.tasks().stream()
                .filter(t -> t.category() == ProgramStepCategory.DRINKING_MEDICINE)
                .findFirst().orElseThrow();
        // 2,000 birds * 0.5 gói / 1,000 birds = 1.000 gói
        assertThat(drinkTask.plannedQuantity()).isEqualByComparingTo("1.000");
        assertThat(drinkTask.method()).isEqualTo(AdministrationMethod.HAND_DRINKER);

        // Confirm task -> deducts 1 pack -> stock 9.000000 and books 50,000 VND MEDICINE expense
        dailyPlanService.confirm(cycle.getId(),
                new com.farmshift.backendFarmShift.dto.request.DailyTaskConfirmRequest(today, drinkTask.key(), null, null, null),
                "owner@farm.test", true);

        InventoryItem afterConfirm = inventoryRepository.findById(lot.getId()).orElseThrow();
        assertThat(afterConfirm.getStock()).isEqualByComparingTo("9.000000");
        List<CycleExpense> expenses = expenseRepository.findAllByCycleIdOrderByExpenseDateDescIdDesc(cycle.getId());
        assertThat(expenses).hasSize(1);
        assertThat(expenses.getFirst().getCategory()).isEqualTo(ExpenseCategory.MEDICINE);
        assertThat(expenses.getFirst().getAmount()).isEqualByComparingTo("50000");

        // Completed work cannot be undone; stock and booked expense remain unchanged.
        Long completedCycleId = cycle.getId();
        org.junit.jupiter.api.Assertions.assertThrows(
                com.farmshift.backendFarmShift.exception.ConflictException.class,
                () -> dailyPlanService.undo(completedCycleId, today, drinkTask.key(), "owner@farm.test", true, true));
        assertThat(inventoryRepository.findById(lot.getId()).orElseThrow().getStock()).isEqualByComparingTo("9.000000");
        assertThat(expenseRepository.findAllByCycleIdOrderByExpenseDateDescIdDesc(cycle.getId())).hasSize(1);

    }

    @Test
    void rejectsNumericUpperBoundOverflowInExcelPreviewCommitAndJsonApiAndScopesSchemaUpgrade() throws Exception {
        byte[] templateBytes = mvc.perform(get(API + "/excel-template")).andReturn().getResponse().getContentAsByteArray();

        // 1. Excel workbook with overflowing DinhMuc, TrongLuongBaoKg, converted bags*weight, and LieuLuong
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(templateBytes))) {
            wb.getSheet(FarmingProgramExcelService.SHEET_INFO).getRow(1).getCell(0).setCellValue("CT Tràn Số");
            // Row 1: bags=10_000_000_000 (<= 1e11) * bagWeight=50 (<= 1e7) / 1 day = 500_000_000_000 (> NUMERIC(14,3))
            Row feed1 = wb.getSheet(FarmingProgramExcelService.SHEET_FEED).getRow(1);
            feed1.getCell(1).setCellValue(1);
            feed1.getCell(4).setCellValue(10_000_000_000d);
            feed1.getCell(5).setCellValue(50d);
            // Row 2: bagWeight exceeds NUMERIC(10,3)
            Row feed2 = wb.getSheet(FarmingProgramExcelService.SHEET_FEED).getRow(2);
            feed2.getCell(5).setCellValue(99_999_999d);
            // Drinking row 1: LieuLuong exceeds NUMERIC(14,3)
            wb.getSheet(FarmingProgramExcelService.SHEET_DRINKING).getRow(1).getCell(4).setCellValue(1e12);
            // Vaccine row 1: DonVi exceeds VARCHAR(50) -> must fail in BOTH preview and commit (never 200 preview / 409 commit)
            wb.getSheet(FarmingProgramExcelService.SHEET_VACCINE).getRow(1).getCell(6).setCellValue("x".repeat(55));

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            MockMultipartFile overflowFile = new MockMultipartFile("file", "overflow.xlsx", XLSX_MIME, baos.toByteArray());

            for (String mode : List.of("preview", "commit")) {
                String resp = mvc.perform(multipart(API + "/import-excel").file(overflowFile).param("mode", mode))
                        .andExpect(status().isUnprocessableEntity())
                        .andExpect(jsonPath("$.errorCode").value("EXCEL_VALIDATION_FAILED"))
                        .andExpect(jsonPath("$.data.valid").value(false))
                        .andReturn().getResponse().getContentAsString();
                JsonNode errors = mapper.readTree(resp).path("data").path("errors");
                assertThat(errors.size()).isGreaterThanOrEqualTo(4);
            }
        }

        // 2. Direct JSON API rejects overflowing quantity / bagWeightKg / converted quantity with 400 Bad Request (not 500 or 409)
        Map<String, Object> badJson = Map.of(
                "name", "CT JSON Tràn Số",
                "breed", "Gà ta",
                "durationDays", 30,
                "steps", List.of(
                        Map.of("category", "FEED", "name", "Cám 1", "dayFrom", 1, "dayTo", 1,
                                "feedInputMode", "BAGS_PER_1000_BIRDS",
                                "bagsPer1000Birds", new BigDecimal("10000000000"),
                                "bagWeightKg", new BigDecimal("50"),
                                "mealsPerDay", 3)
                )
        );
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(badJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("PROGRAM_QUANTITY_OVERFLOW"));

        // 3. Schema runners scope information_schema.columns to CURRENT_SCHEMA() (ignoring other schemas)
        jdbcTemplate.execute("CREATE SCHEMA IF NOT EXISTS other_schema_test");
        try {
            jdbcTemplate.execute("CREATE TABLE other_schema_test.farming_program_steps (feed_input_mode VARCHAR(64))");
            jdbcTemplate.execute("CREATE TABLE other_schema_test.inventory_items (stock NUMERIC(19,6))");
            schemaRunner.run(new org.springframework.boot.DefaultApplicationArguments());
            stockSchemaRunner.run(new org.springframework.boot.DefaultApplicationArguments());
            Integer modeLen = jdbcTemplate.queryForObject(
                    "SELECT character_maximum_length FROM information_schema.columns "
                            + "WHERE LOWER(table_schema) = COALESCE(LOWER(CURRENT_SCHEMA()), 'public') "
                            + "AND LOWER(table_name) = 'farming_program_steps' AND LOWER(column_name) = 'feed_input_mode'",
                    Integer.class);
            assertThat(modeLen).isEqualTo(30);
        } finally {
            jdbcTemplate.execute("DROP SCHEMA IF EXISTS other_schema_test CASCADE");
        }
    }
}
