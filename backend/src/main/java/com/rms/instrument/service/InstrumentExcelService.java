package com.rms.instrument.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.common.BizException;
import com.rms.customer.entity.Customer;
import com.rms.customer.entity.CustomerSite;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.customer.mapper.CustomerSiteMapper;
import com.rms.instrument.dto.ImportResult;
import com.rms.instrument.dto.InstrumentListVO;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class InstrumentExcelService {

    private final InstrumentService instrumentService;
    private final InstrumentMapper instrumentMapper;
    private final CustomerMapper customerMapper;
    private final CustomerSiteMapper customerSiteMapper;

    private static final String[] EXPORT_HEADERS = {
            "二维码", "所属客户", "站点", "品牌", "型号", "序列号", "类别", "资产编号",
            "仪器名称", "配套设备", "服务内容", "不含耗材",
            "生产日期", "购买日期", "保修状态", "健康度", "累计维修", "累计巡检", "累计PM",
            "二维码已贴", "状态", "备注", "创建时间"
    };

    private static final String[] IMPORT_HEADERS = {
            "所属客户", "站点", "品牌", "型号", "序列号", "类别", "资产编号",
            "仪器名称", "配套设备", "服务内容", "不含耗材",
            "生产日期", "购买日期", "保修状态", "备注"
    };

    private static final String[] IMPORT_EXAMPLE = {
            "XX医院", "检验科", "Agilent", "HP6890", "SN12345", "色谱-气相", "ZC-001",
            "气相色谱仪", "顶空进样器、自动进样器", "年度巡检2次+PM1次+故障维修", "进样针、色谱柱",
            "2024-01-15", "2024-03-20", "在保", ""
    };

    public byte[] exportExcel(String keyword, String brand, String category,
                              Long customerId, Long siteId) {
        List<InstrumentListVO> list = instrumentService.listAll(keyword, brand, category, customerId, siteId);

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet("仪器列表");

            // ── Styles ──────────────────────────────────────
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle evenRowStyle = createEvenRowStyle(wb);
            CellStyle oddRowStyle = createPlainStyle(wb);
            CellStyle dateStyle = createDateStyle(wb, "yyyy-MM-dd");
            CellStyle dateTimeStyle = createDateStyle(wb, "yyyy-MM-dd HH:mm");

            // ── Header row ──────────────────────────────────
            XSSFRow headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(28);
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                XSSFCell cell = headerRow.createCell(i);
                cell.setCellValue(EXPORT_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            // ── Data rows ───────────────────────────────────
            int rowIdx = 1;
            for (InstrumentListVO vo : list) {
                XSSFRow row = sheet.createRow(rowIdx);
                row.setHeightInPoints(22);
                CellStyle rowStyle = (rowIdx % 2 == 0) ? evenRowStyle : oddRowStyle;

                int col = 0;
                setCell(row, col++, vo.getQrCode(), rowStyle);
                setCell(row, col++, vo.getCustomerName(), rowStyle);
                setCell(row, col++, vo.getSiteName(), rowStyle);
                setCell(row, col++, vo.getBrand(), rowStyle);
                setCell(row, col++, vo.getModel(), rowStyle);
                setCell(row, col++, vo.getSerialNo(), rowStyle);
                setCell(row, col++, vo.getCategory(), rowStyle);
                setCell(row, col++, vo.getAssetNo(), rowStyle);
                setCell(row, col++, vo.getInstrumentName(), rowStyle);
                setCell(row, col++, vo.getAccessories(), rowStyle);
                setCell(row, col++, vo.getServiceScope(), rowStyle);
                setCell(row, col++, vo.getExcludeConsumables(), rowStyle);

                // Date columns
                setCell(row, col++, vo.getManufactureDate() != null ? vo.getManufactureDate().toString() : "", dateStyle);
                setCell(row, col++, vo.getPurchaseDate() != null ? vo.getPurchaseDate().toString() : "", dateStyle);

                setCell(row, col++, vo.getWarrantyStatus(), rowStyle);
                setCellNumeric(row, col++, vo.getHealthScore() != null ? vo.getHealthScore() : 0, rowStyle);
                setCellNumeric(row, col++, vo.getTotalRepairs() != null ? vo.getTotalRepairs() : 0, rowStyle);
                setCellNumeric(row, col++, vo.getTotalInspections() != null ? vo.getTotalInspections() : 0, rowStyle);
                setCellNumeric(row, col++, vo.getTotalPms() != null ? vo.getTotalPms() : 0, rowStyle);
                setCell(row, col++, vo.getQrPrinted() != null && vo.getQrPrinted() == 1 ? "已贴" : "未贴", rowStyle);
                setCell(row, col++, vo.getStatus() != null && vo.getStatus() == 1 ? "启用" : "停用", rowStyle);
                setCell(row, col++, vo.getRemark() != null ? vo.getRemark() : "", rowStyle);

                // Created time
                setCell(row, col, vo.getCreatedAt() != null ? vo.getCreatedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) : "", dateTimeStyle);

                rowIdx++;
            }

            // ── Column widths ───────────────────────────────
            int[] minChars = {14, 12, 10, 12, 14, 16, 12, 12, 14, 24, 24, 24, 12, 12, 10, 8, 8, 8, 8, 8, 8, 20, 16};
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
                int autoW = sheet.getColumnWidth(i);
                int minW = minChars[i] * 256 + 512;
                if (autoW < minW) sheet.setColumnWidth(i, minW);
            }

            // ── Freeze header + auto-filter ─────────────────
            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, EXPORT_HEADERS.length - 1));

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            wb.write(bos);
            return bos.toByteArray();
        } catch (IOException e) {
            throw BizException.of(500, "导出失败：" + e.getMessage());
        }
    }

    private void setCell(XSSFRow row, int col, String value, CellStyle style) {
        XSSFCell cell = row.createCell(col);
        cell.setCellValue(value != null ? value : "");
        cell.setCellStyle(style);
    }

    private void setCellNumeric(XSSFRow row, int col, int value, CellStyle style) {
        XSSFCell cell = row.createCell(col);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private CellStyle createPlainStyle(XSSFWorkbook wb) {
        CellStyle style = wb.createCellStyle();
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setTopBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setLeftBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setRightBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    private CellStyle createEvenRowStyle(XSSFWorkbook wb) {
        CellStyle style = createPlainStyle(wb);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private CellStyle createDateStyle(XSSFWorkbook wb, String pattern) {
        CellStyle style = createPlainStyle(wb);
        DataFormat fmt = wb.createDataFormat();
        style.setDataFormat(fmt.getFormat(pattern));
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    public byte[] generateImportTemplate() {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet("仪器导入");
            CellStyle headerStyle = createHeaderStyle(wb);

            // Header row
            XSSFRow headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(28);
            for (int i = 0; i < IMPORT_HEADERS.length; i++) {
                XSSFCell cell = headerRow.createCell(i);
                cell.setCellValue(IMPORT_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            // Example row with soft yellow fill + borders
            XSSFRow exampleRow = sheet.createRow(1);
            exampleRow.setHeightInPoints(22);
            CellStyle exampleStyle = wb.createCellStyle();
            exampleStyle.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
            exampleStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            exampleStyle.setBorderTop(BorderStyle.THIN);
            exampleStyle.setBorderBottom(BorderStyle.THIN);
            exampleStyle.setBorderLeft(BorderStyle.THIN);
            exampleStyle.setBorderRight(BorderStyle.THIN);
            exampleStyle.setTopBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
            exampleStyle.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
            exampleStyle.setLeftBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
            exampleStyle.setRightBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
            exampleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            for (int i = 0; i < IMPORT_EXAMPLE.length; i++) {
                XSSFCell cell = exampleRow.createCell(i);
                cell.setCellValue(IMPORT_EXAMPLE[i]);
                cell.setCellStyle(exampleStyle);
            }

            // Column widths
            int[] minChars = {14, 10, 14, 14, 16, 12, 12, 14, 24, 24, 24, 12, 12, 10, 20};
            for (int i = 0; i < IMPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
                int autoW = sheet.getColumnWidth(i);
                int minW = minChars[i] * 256 + 512;
                if (autoW < minW) sheet.setColumnWidth(i, minW);
            }

            sheet.createFreezePane(0, 1);

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            wb.write(bos);
            return bos.toByteArray();
        } catch (IOException e) {
            throw BizException.of(500, "生成模板失败：" + e.getMessage());
        }
    }

    public ImportResult importFromExcel(MultipartFile file, Long overrideCustomerId) {
        // Validate file
        if (file == null || file.isEmpty()) {
            throw BizException.of(400, "请上传文件");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.endsWith(".xlsx")) {
            throw BizException.of(400, "仅支持 .xlsx 格式");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw BizException.of(400, "文件不能超过 5MB");
        }

        // Pre-load customers: name/shortName -> id
        List<Customer> allCustomers = customerMapper.selectList(null);
        Map<String, Long> customerMap = new HashMap<>();
        for (Customer c : allCustomers) {
            if (c.getName() != null) customerMap.putIfAbsent(c.getName(), c.getId());
            if (c.getShortName() != null) customerMap.putIfAbsent(c.getShortName(), c.getId());
        }

        // Pre-load sites: siteName -> (customerId -> siteId)
        List<CustomerSite> allSites = customerSiteMapper.selectList(null);
        Map<String, Map<Long, Long>> siteMap = new HashMap<>();
        for (CustomerSite s : allSites) {
            siteMap.computeIfAbsent(s.getName(), k -> new HashMap<>())
                    .put(s.getCustomerId(), s.getId());
        }

        Set<String> existingInstrumentKeys = loadExistingInstrumentKeys();
        Set<String> importedInstrumentKeys = new HashSet<>();
        List<ImportResult.RowError> errors = new ArrayList<>();
        int totalRows = 0;
        int successCount = 0;

        try (XSSFWorkbook wb = new XSSFWorkbook(file.getInputStream())) {
            XSSFSheet sheet = wb.getSheetAt(0);
            if (sheet == null || sheet.getLastRowNum() < 1) {
                throw BizException.of(400, "文件为空或缺少数据行");
            }

            // Validate header
            XSSFRow headerRow = sheet.getRow(0);
            if (!validateHeader(headerRow)) {
                throw BizException.of(400, "模板格式不正确，请使用系统提供的导入模板");
            }

            for (int rowIdx = 1; rowIdx <= sheet.getLastRowNum(); rowIdx++) {
                XSSFRow row = sheet.getRow(rowIdx);
                if (row == null || isEmptyRow(row)) continue;

                totalRows++;
                List<String> rowErrors = new ArrayList<>();

                // Read cells
                String customerName = getCellString(row, 0);
                String siteName = getCellString(row, 1);
                String brand = getCellString(row, 2);
                String model = getCellString(row, 3);
                String serialNo = getCellString(row, 4);
                String category = getCellString(row, 5);
                String assetNo = getCellString(row, 6);
                String instrumentName = getCellString(row, 7);
                String accessories = getCellString(row, 8);
                String serviceScope = getCellString(row, 9);
                String excludeConsumables = getCellString(row, 10);
                String manufactureDateStr = getCellString(row, 11);
                String purchaseDateStr = getCellString(row, 12);
                String warrantyStatus = getCellString(row, 13);
                String remark = getCellString(row, 14);

                // Validate required fields
                if (overrideCustomerId == null && !StringUtils.hasText(customerName)) rowErrors.add("所属客户不能为空");
                if (!StringUtils.hasText(brand)) rowErrors.add("品牌不能为空");
                if (!StringUtils.hasText(model)) rowErrors.add("型号不能为空");
                if (!StringUtils.hasText(category)) rowErrors.add("类别不能为空");

                // Resolve customer (overrideCustomerId takes precedence)
                Long customerId = overrideCustomerId;
                if (customerId == null && StringUtils.hasText(customerName)) {
                    customerId = customerMap.get(customerName);
                    if (customerId == null) {
                        rowErrors.add("客户'" + customerName + "'不存在");
                    }
                } else if (customerId == null) {
                    rowErrors.add("所属客户不能为空");
                }

                if (customerId != null) {
                    rowErrors.addAll(checkDuplicateInstrument(
                            customerId, serialNo, assetNo, existingInstrumentKeys, importedInstrumentKeys));
                }

                // Resolve site (optional)
                Long siteId = null;
                if (StringUtils.hasText(siteName) && customerId != null) {
                    Map<Long, Long> siteByCustomer = siteMap.get(siteName);
                    if (siteByCustomer != null) {
                        siteId = siteByCustomer.get(customerId);
                    }
                    if (siteId == null) {
                        rowErrors.add("站点'" + siteName + "'不存在（已忽略）");
                    }
                }

                // Parse dates
                LocalDate manufactureDate = parseDate(manufactureDateStr);
                LocalDate purchaseDate = parseDate(purchaseDateStr);

                if (!rowErrors.isEmpty()) {
                    errors.add(new ImportResult.RowError(rowIdx + 1,
                            "第" + (rowIdx + 1) + "行: " + String.join("; ", rowErrors)));
                    continue;
                }

                // Build and create instrument
                Instrument inst = new Instrument();
                inst.setCustomerId(customerId);
                inst.setSiteId(siteId);
                inst.setBrand(brand);
                inst.setModel(model);
                inst.setSerialNo(serialNo);
                inst.setCategory(category);
                inst.setAssetNo(assetNo);
                inst.setInstrumentName(instrumentName);
                inst.setAccessories(accessories);
                inst.setServiceScope(serviceScope);
                inst.setExcludeConsumables(excludeConsumables);
                inst.setManufactureDate(manufactureDate);
                inst.setPurchaseDate(purchaseDate);
                inst.setWarrantyStatus(warrantyStatus);
                inst.setRemark(remark);

                try {
                    instrumentService.create(inst);
                    addInstrumentKeys(customerId, serialNo, assetNo, importedInstrumentKeys);
                    successCount++;
                } catch (Exception e) {
                    errors.add(new ImportResult.RowError(rowIdx + 1,
                            "第" + (rowIdx + 1) + "行: 创建失败 - " + e.getMessage()));
                }
            }
        } catch (BizException e) {
            throw e;
        } catch (IOException e) {
            throw BizException.of(400, "文件解析失败：" + e.getMessage());
        }

        ImportResult result = new ImportResult();
        result.setTotalRows(totalRows);
        result.setSuccessCount(successCount);
        result.setErrorCount(totalRows - successCount);
        result.setErrors(errors);
        return result;
    }

    private Set<String> loadExistingInstrumentKeys() {
        List<Instrument> instruments = instrumentMapper.selectList(
                new LambdaQueryWrapper<Instrument>().eq(Instrument::getStatus, 1));
        Set<String> keys = new HashSet<>();
        for (Instrument inst : instruments) {
            addInstrumentKeys(inst.getCustomerId(), inst.getSerialNo(), inst.getAssetNo(), keys);
        }
        return keys;
    }

    private List<String> checkDuplicateInstrument(Long customerId, String serialNo, String assetNo,
                                                  Set<String> existingKeys, Set<String> importedKeys) {
        List<String> errors = new ArrayList<>();
        String serialKey = instrumentKey(customerId, "SN", serialNo);
        if (serialKey != null) {
            if (existingKeys.contains(serialKey)) {
                errors.add("同一客户下序列号'" + serialNo + "'已存在");
            } else if (importedKeys.contains(serialKey)) {
                errors.add("本次导入文件中序列号'" + serialNo + "'重复");
            }
        }
        String assetKey = instrumentKey(customerId, "ASSET", assetNo);
        if (assetKey != null) {
            if (existingKeys.contains(assetKey)) {
                errors.add("同一客户下资产编号'" + assetNo + "'已存在");
            } else if (importedKeys.contains(assetKey)) {
                errors.add("本次导入文件中资产编号'" + assetNo + "'重复");
            }
        }
        return errors;
    }

    private void addInstrumentKeys(Long customerId, String serialNo, String assetNo, Set<String> keys) {
        String serialKey = instrumentKey(customerId, "SN", serialNo);
        if (serialKey != null) keys.add(serialKey);
        String assetKey = instrumentKey(customerId, "ASSET", assetNo);
        if (assetKey != null) keys.add(assetKey);
    }

    private String instrumentKey(Long customerId, String type, String value) {
        if (customerId == null || !StringUtils.hasText(value)) return null;
        return customerId + "|" + type + "|" + value.trim().toUpperCase(Locale.ROOT);
    }

    private boolean validateHeader(XSSFRow headerRow) {
        if (headerRow == null) return false;
        for (int i = 0; i < IMPORT_HEADERS.length; i++) {
            String actual = getCellString(headerRow, i);
            if (!IMPORT_HEADERS[i].equals(actual)) return false;
        }
        return true;
    }

    private boolean isEmptyRow(XSSFRow row) {
        for (int i = 0; i < IMPORT_HEADERS.length; i++) {
            if (StringUtils.hasText(getCellString(row, i))) return false;
        }
        return true;
    }

    private String getCellString(XSSFRow row, int col) {
        XSSFCell cell = row.getCell(col);
        if (cell == null) return "";
        if (cell.getCellType() == CellType.STRING) return cell.getStringCellValue().trim();
        if (cell.getCellType() == CellType.NUMERIC) {
            // Handle numeric cells (e.g. numbers entered without text format)
            double val = cell.getNumericCellValue();
            if (val == Math.floor(val) && !Double.isInfinite(val)) {
                return String.valueOf((long) val);
            }
            return String.valueOf(val);
        }
        if (cell.getCellType() == CellType.BLANK) return "";
        return cell.toString().trim();
    }

    private LocalDate parseDate(String dateStr) {
        if (!StringUtils.hasText(dateStr)) return null;
        try {
            return LocalDate.parse(dateStr, DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        } catch (Exception e) {
            return null;
        }
    }

    private CellStyle createHeaderStyle(XSSFWorkbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 11);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.LIGHT_CORNFLOWER_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderTop(BorderStyle.MEDIUM);
        style.setBorderBottom(BorderStyle.MEDIUM);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setTopBorderColor(IndexedColors.DARK_BLUE.getIndex());
        style.setBottomBorderColor(IndexedColors.DARK_BLUE.getIndex());
        return style;
    }
}
