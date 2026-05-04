package com.rms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
class CustomerApiTests {

    @Autowired
    MockMvc mvc;

    @Test
    void listCustomers_returnsSeeded() throws Exception {
        mvc.perform(get("/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.list[0].name").exists());
    }

    @Test
    void searchByKeyword() throws Exception {
        mvc.perform(get("/customers").param("keyword", "质检"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void getCustomerDetail() throws Exception {
        mvc.perform(get("/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("广东省XX质检院"))
                .andExpect(jsonPath("$.data.creditCode").value("12440000MB1E23456X"));
    }

    @Test
    void createCustomer() throws Exception {
        String body = """
                {
                  "name": "测试客户-单元测试",
                  "creditCode": "99999999TESTINGXX1",
                  "customerLevel": "CITY",
                  "industry": "INSPECTION",
                  "region": "440300",
                  "regionName": "深圳"
                }
                """;
        mvc.perform(post("/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isNumber());
    }

    @Test
    void customerInstrumentCountReflects() throws Exception {
        mvc.perform(get("/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("广东省XX质检院"));

        mvc.perform(get("/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[?(@.id == 1)].instrumentCount").exists());
    }

    @Test
    void createCustomer_validationFails() throws Exception {
        String body = """
                { "name": "" }
                """;
        mvc.perform(post("/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }
}
