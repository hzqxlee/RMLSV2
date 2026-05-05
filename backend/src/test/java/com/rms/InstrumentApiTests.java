package com.rms;

import com.jayway.jsonpath.JsonPath;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayOutputStream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
class InstrumentApiTests {

    @Autowired
    MockMvc mvc;

    @Test
    void listInstruments_returnsSeeded() throws Exception {
        mvc.perform(get("/instruments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(7));
    }

    @Test
    void filterByCustomer() throws Exception {
        mvc.perform(get("/instruments").param("customerId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4));
    }

    @Test
    void filterByBrand() throws Exception {
        mvc.perform(get("/instruments").param("brand", "Agilent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4));
    }

    @Test
    void getByQrCode() throws Exception {
        mvc.perform(get("/instruments/by-qr/RMS-7F3A2B1C"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.brand").value("Agilent"))
                .andExpect(jsonPath("$.data.model").value("HP6890"));
    }

    @Test
    void createInstrument_generatesQrCode() throws Exception {
        String body = """
                {
                  "customerId": 1,
                  "siteId": 1,
                  "brand": "TestBrand",
                  "model": "TEST-001",
                  "category": "测试类",
                  "serialNo": "TEST-SN-001"
                }
                """;
        mvc.perform(post("/instruments").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isNumber());
    }

    @Test
    void createInstrument_missingFields_returns400() throws Exception {
        String body = """
                { "brand": "Xyz" }
                """;
        mvc.perform(post("/instruments").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void deleteInstrument_hidesFromListAndDetail() throws Exception {
        String body = """
                {
                  "customerId": 1,
                  "siteId": 1,
                  "brand": "DeleteBrand",
                  "model": "DEL-001",
                  "category": "测试类",
                  "serialNo": "DELETE-SN-001"
                }
                """;
        String createRes = mvc.perform(post("/instruments").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(createRes, "$.data");

        mvc.perform(delete("/instruments/{id}", id.longValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/instruments/{id}", id.longValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404));

        mvc.perform(get("/instruments").param("keyword", "DELETE-SN-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void importInstrument_rejectsDuplicateSerialNo() throws Exception {
        MockMultipartFile file = importFile("CN12345678", "IMPORT-UNIQUE-001");

        mvc.perform(multipart("/instruments/import")
                        .file(file)
                        .param("customerId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.successCount").value(0))
                .andExpect(jsonPath("$.data.errorCount").value(1))
                .andExpect(jsonPath("$.data.errors[0].message").value(org.hamcrest.Matchers.containsString("序列号'CN12345678'已存在")));
    }

    @Test
    void markQrPrinted_updatesFlag() throws Exception {
        mvc.perform(post("/instruments/4/mark-qr-printed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/instruments/4"))
                .andExpect(jsonPath("$.data.qrPrinted").value(1));
    }

    private MockMultipartFile importFile(String serialNo, String assetNo) throws Exception {
        String[] headers = {
                "所属客户", "站点", "品牌", "型号", "序列号", "类别", "资产编号",
                "仪器名称", "配套设备", "服务内容", "不含耗材",
                "生产日期", "购买日期", "保修状态", "备注"
        };
        String[] values = {
                "", "一楼色谱室", "Agilent", "HP6890", serialNo, "色谱-气相", assetNo,
                "气相色谱仪", "", "", "",
                "", "", "在保", ""
        };

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            XSSFSheet sheet = wb.createSheet("仪器导入");
            XSSFRow headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) headerRow.createCell(i).setCellValue(headers[i]);
            XSSFRow dataRow = sheet.createRow(1);
            for (int i = 0; i < values.length; i++) dataRow.createCell(i).setCellValue(values[i]);
            wb.write(bos);
            return new MockMultipartFile("file", "instruments.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bos.toByteArray());
        }
    }
}
