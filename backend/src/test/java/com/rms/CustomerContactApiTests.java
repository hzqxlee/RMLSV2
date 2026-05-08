package com.rms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
class CustomerContactApiTests {

    @Autowired
    MockMvc mvc;

    @Test
    void contactsCanBeManagedUnderCustomer() throws Exception {
        Long customerId = createCustomer();

        mvc.perform(get("/customers/" + customerId + "/contacts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        Long firstId = createContact(customerId, "张经理", "13900009991", true);
        Long secondId = createContact(customerId, "李主任", "13900009992", true);

        mvc.perform(get("/customers/" + customerId + "/contacts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(secondId))
                .andExpect(jsonPath("$.data[0].isPrimary").value(1))
                .andExpect(jsonPath("$.data[1].id").value(firstId))
                .andExpect(jsonPath("$.data[1].isPrimary").value(0));

        String duplicate = """
                {
                  "name": "重复电话",
                  "phone": "13900009992"
                }
                """;
        mvc.perform(post("/customers/" + customerId + "/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        mvc.perform(delete("/customers/" + customerId + "/contacts/" + secondId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/customers/" + customerId + "/contacts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(firstId));
    }

    private Long createCustomer() throws Exception {
        String body = """
                {
                  "name": "联系人测试客户",
                  "shortName": "联系人测试",
                  "customerLevel": "CITY",
                  "industry": "Test",
                  "region": "310000",
                  "regionName": "上海"
                }
                """;
        String resp = mvc.perform(post("/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        return extractId(resp);
    }

    private Long createContact(Long customerId, String name, String phone, boolean primary) throws Exception {
        String body = """
                {
                  "name": "%s",
                  "position": "设备负责人",
                  "phone": "%s",
                  "email": "contact@example.com",
                  "isPrimary": %d,
                  "canApprove": 1
                }
                """.formatted(name, phone, primary ? 1 : 0);
        String resp = mvc.perform(post("/customers/" + customerId + "/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        return extractId(resp);
    }

    private Long extractId(String response) {
        Matcher matcher = Pattern.compile("\"data\":(\\d+)").matcher(response);
        org.junit.jupiter.api.Assertions.assertTrue(matcher.find(), "expect numeric data id in response");
        return Long.valueOf(matcher.group(1));
    }
}
