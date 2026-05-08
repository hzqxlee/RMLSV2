package com.rms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rms.plan.entity.ServicePlan;
import com.rms.plan.mapper.ServicePlanMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
class ContractApiTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    ServicePlanMapper servicePlanMapper;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void listContracts_returnsSeeded() throws Exception {
        mvc.perform(get("/contracts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)));
    }

    @Test
    void filterByType() throws Exception {
        mvc.perform(get("/contracts").param("type", "AMC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)));
    }

    @Test
    void filterByStatus() throws Exception {
        mvc.perform(get("/contracts").param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)));
    }

    @Test
    void ledgerForSeededAmc_preservesFullContractAmount() throws Exception {
        mvc.perform(get("/contracts/1/ledger"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.contractNo").value("HT202604-0012"))
                .andExpect(jsonPath("$.data.contractAmount").value(480000.0))
                .andExpect(jsonPath("$.data.totalCost").value(385.0))
                .andExpect(jsonPath("$.data.revenue").value(480000.0))
                .andExpect(jsonPath("$.data.grossProfit").value(479615.0))
                .andExpect(jsonPath("$.data.monthlyTrend[0].month").value("2026-01"));
    }

    @Test
    void amcMonthlyTrend_startsAtContractStartMonth() throws Exception {
        String resp = mvc.perform(get("/amc-customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        JsonNode data = objectMapper.readTree(resp).path("data");
        assertEquals(
                data.path("contract").path("startDate").asText().substring(0, 7),
                data.path("monthlyTrend").get(0).path("month").asText());
    }

    @Test
    void createContract_generatesNo() throws Exception {
        String body = """
                {
                  "customerId": 1,
                  "contractType": "REPAIR",
                  "startDate": "2026-04-15",
                  "endDate": "2026-04-30",
                  "amount": 12000.00
                }
                """;
        mvc.perform(post("/contracts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void createContract_endBeforeStart_fails() throws Exception {
        String body = """
                {
                  "customerId": 1,
                  "contractType": "AMC",
                  "startDate": "2026-06-01",
                  "endDate": "2026-01-01",
                  "amount": 100000
                }
                """;
        mvc.perform(post("/contracts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void approveContract() throws Exception {
        String body = """
                {
                  "customerId": 1,
                  "contractType": "REPAIR",
                  "startDate": "2026-05-01",
                  "endDate": "2026-05-10",
                  "amount": 8000
                }
                """;
        String resp = mvc.perform(post("/contracts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();

        // extract id from response json (simple regex, format {"code":0,"msg":"ok","data":123})
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"data\":(\\d+)").matcher(resp);
        org.junit.jupiter.api.Assertions.assertTrue(m.find(), "expect data id in response");
        String id = m.group(1);

        mvc.perform(get("/contracts/" + id))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));

        mvc.perform(post("/contracts/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/contracts/" + id))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    void approveAmcContract_generatesServicePlans() throws Exception {
        String body = """
                {
                  "customerId": 1,
                  "contractType": "AMC",
                  "startDate": "2026-06-01",
                  "endDate": "2026-12-31",
                  "amount": 180000
                }
                """;
        String resp = mvc.perform(post("/contracts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();

        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"data\":(\\d+)").matcher(resp);
        org.junit.jupiter.api.Assertions.assertTrue(m.find(), "expect data id in response");
        Long id = Long.valueOf(m.group(1));

        String instrumentBody = """
                {
                  "instrumentId": 1,
                  "inspectionFreq": 2,
                  "pmFreq": 1,
                  "partsPolicy": "FULL"
                }
                """;
        mvc.perform(post("/contracts/" + id + "/instruments").contentType(MediaType.APPLICATION_JSON).content(instrumentBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(post("/contracts/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Long planCount = servicePlanMapper.selectCount(
                new LambdaQueryWrapper<ServicePlan>()
                        .eq(ServicePlan::getContractId, id));
        org.junit.jupiter.api.Assertions.assertEquals(3L, planCount);
    }

    @Test
    void approveAmcContract_withoutInstrument_failsAndKeepsDraft() throws Exception {
        String body = """
                {
                  "customerId": 1,
                  "contractType": "AMC",
                  "startDate": "2026-07-01",
                  "endDate": "2026-12-31",
                  "amount": 120000
                }
                """;
        String resp = mvc.perform(post("/contracts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();

        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"data\":(\\d+)").matcher(resp);
        org.junit.jupiter.api.Assertions.assertTrue(m.find(), "expect data id in response");
        String id = m.group(1);

        mvc.perform(post("/contracts/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        mvc.perform(get("/contracts/" + id))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
    }
}
