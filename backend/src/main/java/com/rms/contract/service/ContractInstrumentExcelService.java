package com.rms.contract.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.common.BizException;
import com.rms.contract.entity.ContractInstrument;
import com.rms.contract.mapper.ContractInstrumentMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.*;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ContractInstrumentExcelService {

    private final ContractInstrumentMapper contractInstrumentMapper;
    private final InstrumentMapper instrumentMapper;

    private static final String[] EXPORT_HEADERS = {
            "仪器ID", "二维码", "仪器名称", "品牌", "型号", "出厂编号", "类别",
            "巡检1次数/年", "巡检1要求", "巡检2次数/年", "巡检2要求",
            "PM次数/年", "PM要求", "配件政策", "配件限额", "备注"
    };

    private static final String[] IMPORT_HEADERS = {
            "仪器ID", "仪器名称", "品牌", "型号", "出厂编号",
            "巡检1次数/年", "巡检1要求", "巡检2次数/年", "巡检2要求",
            "PM次数/年", "PM要求", "配件政策", "配件限额", "备注"
    };

    // IMPORT_EXAMPLE must match IMPORT_HEADERS length (14)
    private static final String[] IMPORT_EXAMPLE = {
            "1", "气相色谱仪", "Agilent", "HP6890", "SN12345",
            "2", "外观检查+性能验证", "1", "全面深度保养",
            "1", "更换耗材+校准", "FULL", "", ""
    };

    public byte[] exportInstruments(Long contractId) {
        List<Map<String, Object>> list = contractInstrumentMapper.listWithInstrument(contractId);

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet("覆盖仪器");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle evenRowStyle = createEvenRowStyle(wb);
            CellStyle oddRowStyle = createPlainStyle(wb);

            XSSFRow headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(28);
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                XSSFCell cell = headerRow.createCell(i);
                cell.setCellValue(EXPORT_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (Map<String, Object> m : list) {
                XSSFRow row = sheet.createRow(rowIdx);
                row.setHeightInPoints(22);
                CellStyle rowStyle = (rowIdx % 2 == 0) ? evenRowStyle : oddRowStyle;

                int col = 0;
                setCellNumeric(row, col++, getInt(m, "instrument_id"), rowStyle);
                setCell(row, col++, getStr(m, "qr_code"), rowStyle);
                setCell(row, col++, getStr(m, "instrument_name"), rowStyle);
                setCell(row, col++, getStr(m, "brand"), rowStyle);
                setCell(row, col++, getStr(m, "model"), rowStyle);
                setCell(row, col++, getStr(m, "serial_no"), rowStyle);
                setCell(row, col++, getStr(m, "category"), rowStyle);
                setCellNumeric(row, col++, getInt(m, "inspection_freq"), rowStyle);
                setCell(row, col++, getStr(m, "inspection_req"), rowStyle);
                setCellNumeric(row, col++, getInt(m, "inspection_2_freq"), rowStyle);
                setCell(row, col++, getStr(m, "inspection_2_req"), rowStyle);
                setCellNumeric(row, col++, getInt(m, "pm_freq"), rowStyle);
                setCell(row, col++, getStr(m, "pm_req"), rowStyle);
                setCell(row, col++, getStr(m, "parts_policy"), rowStyle);
                setCell(row, col++, m.get("parts_limit_amount") != null ? m.get("parts_limit_amount").toString() : "", rowStyle);
                setCell(row, col, getStr(m, "remark"), rowStyle);

                rowIdx++;
            }

            int[] minChars = {10, 14, 14, 14, 16, 16, 12, 12, 24, 12, 24, 12, 24, 10, 12, 20};
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
                int autoW = sheet.getColumnWidth(i);
                int minW = minChars[i] * 256 + 512;
                if (autoW < minW) sheet.setColumnWidth(i, minW);
            }

            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new CellRangeAddress(0, 0, 0, EXPORT_HEADERS.length - 1));

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            wb.write(bos);
            return bos.toByteArray();
        } catch (IOException e) {
            throw BizException.of(500, "导出失败：" + e.getMessage());
        }
    }

    public byte[] generateImportTemplate() {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet("覆盖仪器导入");
            CellStyle headerStyle = createHeaderStyle(wb);

            XSSFRow headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(28);
            for (int i = 0; i < IMPORT_HEADERS.length; i++) {
                XSSFCell cell = headerRow.createCell(i);
                cell.setCellValue(IMPORT_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            XSSFRow exampleRow = sheet.createRow(1);
            exampleRow.setHeightInPoints(22);
            CellStyle exampleStyle = wb.createCellStyle();
            exampleStyle.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
            exampleStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            exampleStyle.setBorderTop(BorderStyle.THIN);
            exampleStyle.setBorderBottom(BorderStyle.THIN);
            exampleStyle.setBorderLeft(BorderStyle.THIN);
            exampleStyle.setBorderRight(BorderStyle.THIN);
            exampleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            for (int i = 0; i < IMPORT_EXAMPLE.length; i++) {
                XSSFCell cell = exampleRow.createCell(i);
                cell.setCellValue(IMPORT_EXAMPLE[i]);
                cell.setCellStyle(exampleStyle);
            }

            // 添加说明行
            XSSFRow noteRow = sheet.createRow(2);
            CellStyle noteStyle = wb.createCellStyle();
            Font noteFont = wb.createFont();
            noteFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            noteFont.setItalic(true);
            noteStyle.setFont(noteFont);
            XSSFCell noteCell = noteRow.createCell(0);
            noteCell.setCellValue("仪器ID优先；没有ID时可填写该客户仪器清单里的唯一出厂编号，系统只会绑定已有仪器档案。配件政策：FULL(全包)/LIMIT(限额)/EXCLUDE(自费)/CONSUMABLE_ONLY(仅耗材)");
            noteCell.setCellStyle(noteStyle);

            int[] minChars = {10, 14, 14, 16, 16, 12, 24, 12, 24, 12, 24, 10, 12, 20};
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

    public Map<String, Object> importInstruments(Long contractId, byte[] fileBytes, Long customerId) {
        List<String> errors = new ArrayList<>();
        int totalRows = 0;
        int added = 0;
        int skipped = 0;

        // 获取客户名下所有仪器（用于验证和按出厂编号精确匹配）
        Map<Long, Instrument> customerInstrumentMap = new HashMap<>();
        Map<String, List<Instrument>> customerSerialMap = new HashMap<>();
        if (customerId != null) {
            LambdaQueryWrapper<Instrument> qw = new LambdaQueryWrapper<>();
            qw.eq(Instrument::getCustomerId, customerId).eq(Instrument::getStatus, 1);
            List<Instrument> insts = instrumentMapper.selectList(qw);
            for (Instrument i : insts) {
                customerInstrumentMap.put(i.getId(), i);
                String serialKey = normalizeKey(i.getSerialNo());
                if (!serialKey.isEmpty()) {
                    customerSerialMap.computeIfAbsent(serialKey, k -> new ArrayList<>()).add(i);
                }
            }
        }

        // 获取已绑定的仪器ID
        Set<Long> coveredIds = new HashSet<>();
        LambdaQueryWrapper<ContractInstrument> cqw = new LambdaQueryWrapper<>();
        cqw.eq(ContractInstrument::getContractId, contractId);
        for (ContractInstrument ci : contractInstrumentMapper.selectList(cqw)) {
            coveredIds.add(ci.getInstrumentId());
        }

        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(fileBytes))) {
            XSSFSheet sheet = wb.getSheetAt(0);
            if (sheet == null || sheet.getLastRowNum() < 1) {
                throw BizException.of(400, "文件为空");
            }

            // 检测表头格式：导出格式(含二维码+类别) or 导入模板格式(含仪器名称)
            XSSFRow headerRow = sheet.getRow(0);
            boolean isExportFormat = detectExportFormat(headerRow);
            if (!isExportFormat && !validateImportHeader(headerRow)) {
                throw BizException.of(400, "模板格式不正确，请使用系统提供的导入模板或直接导入导出的文件");
            }

            for (int rowIdx = 1; rowIdx <= sheet.getLastRowNum(); rowIdx++) {
                XSSFRow row = sheet.getRow(rowIdx);
                if (row == null || isEmptyRow(row, isExportFormat ? EXPORT_HEADERS.length : IMPORT_HEADERS.length)) continue;

                totalRows++;
                String instrumentIdStr = getCellString(row, 0);
                String instrumentName;
                String brand, model, serialNo;
                int serviceStartCol;
                if (isExportFormat) {
                    // 导出格式: 仪器ID(0), 二维码(1), 仪器名称(2), 品牌(3), 型号(4), 出厂编号(5), 类别(6), 服务条款从7开始
                    instrumentName = getCellString(row, 2);
                    brand = getCellString(row, 3);
                    model = getCellString(row, 4);
                    serialNo = getCellString(row, 5);
                    serviceStartCol = 7;
                } else {
                    // 导入模板: 仪器ID(0), 仪器名称(1), 品牌(2), 型号(3), 出厂编号(4), 服务条款从5开始
                    instrumentName = getCellString(row, 1);
                    brand = getCellString(row, 2);
                    model = getCellString(row, 3);
                    serialNo = getCellString(row, 4);
                    serviceStartCol = 5;
                }
                String inspectionFreqStr = getCellString(row, serviceStartCol);
                String inspectionReq = getCellString(row, serviceStartCol + 1);
                String inspection2FreqStr = getCellString(row, serviceStartCol + 2);
                String inspection2Req = getCellString(row, serviceStartCol + 3);
                String pmFreqStr = getCellString(row, serviceStartCol + 4);
                String pmReq = getCellString(row, serviceStartCol + 5);
                String partsPolicy = getCellString(row, serviceStartCol + 6);
                String partsLimitStr = getCellString(row, serviceStartCol + 7);
                String remark = getCellString(row, serviceStartCol + 8);

                Instrument matchedInstrument;
                Long instrumentId;
                if (!instrumentIdStr.isEmpty()) {
                    try {
                        instrumentId = Long.parseLong(instrumentIdStr);
                    } catch (NumberFormatException e) {
                        errors.add("第" + (rowIdx + 1) + "行: 仪器ID格式错误");
                        continue;
                    }
                    matchedInstrument = customerId == null ? instrumentMapper.selectById(instrumentId) : customerInstrumentMap.get(instrumentId);
                    if (matchedInstrument == null || matchedInstrument.getStatus() == null || matchedInstrument.getStatus() != 1) {
                        errors.add("第" + (rowIdx + 1) + "行: 仪器ID " + instrumentId + " 不属于该客户或已停用");
                        continue;
                    }
                } else {
                    String serialKey = normalizeKey(serialNo);
                    if (serialKey.isEmpty()) {
                        errors.add("第" + (rowIdx + 1) + "行: 仪器ID为空时必须填写出厂编号");
                        continue;
                    }
                    List<Instrument> matches = customerSerialMap.getOrDefault(serialKey, List.of());
                    if (matches.isEmpty()) {
                        errors.add("第" + (rowIdx + 1) + "行: 未在该客户仪器清单中找到出厂编号 " + serialNo);
                        continue;
                    }
                    if (matches.size() > 1) {
                        errors.add("第" + (rowIdx + 1) + "行: 出厂编号 " + serialNo + " 匹配到多台仪器，请填写仪器ID");
                        continue;
                    }
                    matchedInstrument = matches.get(0);
                    instrumentId = matchedInstrument.getId();
                }

                // 跳过已绑定
                if (coveredIds.contains(instrumentId)) {
                    skipped++;
                    continue;
                }

                ContractInstrument ci = new ContractInstrument();
                ci.setContractId(contractId);
                ci.setInstrumentId(instrumentId);
                ci.setInstrumentName(firstNonBlank(matchedInstrument.getInstrumentName(), instrumentName));
                ci.setBrand(firstNonBlank(matchedInstrument.getBrand(), brand));
                ci.setModel(firstNonBlank(matchedInstrument.getModel(), model));
                ci.setSerialNo(firstNonBlank(matchedInstrument.getSerialNo(), serialNo));
                ci.setInspectionFreq(parseInt(inspectionFreqStr, 2));
                ci.setInspectionReq(inspectionReq);
                ci.setInspection2Freq(parseInt(inspection2FreqStr, 0));
                ci.setInspection2Req(inspection2Req);
                ci.setPmFreq(parseInt(pmFreqStr, 1));
                ci.setPmReq(pmReq);
                ci.setPartsPolicy(partsPolicy.isEmpty() ? "FULL" : partsPolicy);
                if (!partsLimitStr.isEmpty()) {
                    try { ci.setPartsLimitAmount(new BigDecimal(partsLimitStr)); } catch (Exception ignored) {}
                }
                ci.setRemark(remark);

                try {
                    contractInstrumentMapper.insert(ci);
                    coveredIds.add(instrumentId);
                    added++;
                } catch (Exception e) {
                    errors.add("第" + (rowIdx + 1) + "行: 添加失败 - " + e.getMessage());
                }
            }
        } catch (BizException e) {
            throw e;
        } catch (IOException e) {
            throw BizException.of(400, "文件解析失败：" + e.getMessage());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalRows", totalRows);
        result.put("added", added);
        result.put("skipped", skipped);
        result.put("errors", errors);
        return result;
    }

    /** 检测是否为导出格式（第二列是"二维码"）。 */
    private boolean detectExportFormat(XSSFRow headerRow) {
        if (headerRow == null) return false;
        return "二维码".equals(getCellString(headerRow, 1));
    }

    /** 验证导入模板格式的表头（14列，无二维码/类别）。 */
    private boolean validateImportHeader(XSSFRow headerRow) {
        if (headerRow == null) return false;
        for (int i = 0; i < IMPORT_HEADERS.length; i++) {
            String actual = getCellString(headerRow, i);
            if (!IMPORT_HEADERS[i].equals(actual)) return false;
        }
        return true;
    }

    private boolean isEmptyRow(XSSFRow row, int colCount) {
        for (int i = 0; i < colCount; i++) {
            if (!getCellString(row, i).isEmpty()) return false;
        }
        return true;
    }

    private String getCellString(XSSFRow row, int col) {
        XSSFCell cell = row.getCell(col);
        if (cell == null) return "";
        if (cell.getCellType() == CellType.STRING) return cell.getStringCellValue().trim();
        if (cell.getCellType() == CellType.NUMERIC) {
            double val = cell.getNumericCellValue();
            if (val == Math.floor(val) && !Double.isInfinite(val)) {
                return String.valueOf((long) val);
            }
            return String.valueOf(val);
        }
        if (cell.getCellType() == CellType.BLANK) return "";
        return cell.toString().trim();
    }

    private int parseInt(String s, int defaultVal) {
        if (s == null || s.isEmpty()) return defaultVal;
        try { return Integer.parseInt(s); } catch (Exception e) { return defaultVal; }
    }

    private String normalizeKey(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b == null ? "" : b;
    }

    private String getStr(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v != null ? v.toString() : "";
    }

    private int getInt(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v instanceof Number) return ((Number) v).intValue();
        return 0;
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
}
