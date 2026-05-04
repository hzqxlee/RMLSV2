package com.rms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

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
    void markQrPrinted_updatesFlag() throws Exception {
        mvc.perform(post("/instruments/4/mark-qr-printed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/instruments/4"))
                .andExpect(jsonPath("$.data.qrPrinted").value(1));
    }
}
