package com.rms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
@Transactional  // 每个测试结束后自动回滚,避免 create 的用户污染列表断言
class EmployeeApiTests {

    @Autowired MockMvc mvc;

    @Test
    void listEmployees_seededThreeInternalUsers() throws Exception {
        mvc.perform(get("/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                // seed 只有 BOSS/STAFF/ENGINEER 三个内部账号,CUSTOMER 身份被过滤掉
                .andExpect(jsonPath("$.data.total").value(3));
    }

    @Test
    void stats_returnsAllSixKpisInOneShot() throws Exception {
        mvc.perform(get("/employees/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.active").value(3))
                .andExpect(jsonPath("$.data.boss").value(1))
                .andExpect(jsonPath("$.data.staff").value(1))
                .andExpect(jsonPath("$.data.engineer").value(1));
    }

    @Test
    void rolesList_onlyInternalThree() throws Exception {
        mvc.perform(get("/employees/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].code").value("BOSS"))
                .andExpect(jsonPath("$.data[1].code").value("STAFF"))
                .andExpect(jsonPath("$.data[2].code").value("ENGINEER"));
    }

    @Test
    void create_rejectsShortPassword() throws Exception {
        String body = "{\"username\":\"tUser1\",\"password\":\"123\",\"realName\":\"X\",\"roleCode\":\"ENGINEER\"}";
        mvc.perform(post("/employees").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())  // GlobalExceptionHandler 包成 200
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.containsString("密码")));
    }

    @Test
    void create_rejectsInvalidRole() throws Exception {
        String body = "{\"username\":\"tUser2\",\"password\":\"abc123\",\"realName\":\"X\",\"roleCode\":\"CUSTOMER\"}";
        mvc.perform(post("/employees").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void create_rejectsDuplicateUsername() throws Exception {
        String body = "{\"username\":\"boss\",\"password\":\"abc123\",\"realName\":\"X\",\"roleCode\":\"ENGINEER\"}";
        mvc.perform(post("/employees").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.containsString("已存在")));
    }

    @Test
    void create_thenUpdate_thenResetPassword() throws Exception {
        // 1. create
        String createBody = "{\"username\":\"tUser3\",\"password\":\"abc123\",\"realName\":\"Test3\",\"roleCode\":\"ENGINEER\"}";
        String resp = mvc.perform(post("/employees").contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        // 粗暴提取 id(无需解析 JSON)
        Long id = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        // 2. update — 改角色 + realName
        String updBody = "{\"realName\":\"Test3 Updated\",\"roleCode\":\"STAFF\"}";
        mvc.perform(put("/employees/" + id).contentType(MediaType.APPLICATION_JSON).content(updBody))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/employees/" + id))
                .andExpect(jsonPath("$.data.realName").value("Test3 Updated"))
                .andExpect(jsonPath("$.data.roleCode").value("STAFF"));

        // 3. reset password
        String pwBody = "{\"newPassword\":\"newpass789\"}";
        mvc.perform(post("/employees/" + id + "/reset-password")
                        .contentType(MediaType.APPLICATION_JSON).content(pwBody))
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void toggleStatus_lastBossCannotBeDisabled() throws Exception {
        // id=1 是 boss 角色的唯一一个,停用应被拒
        mvc.perform(post("/employees/1/toggle-status"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.containsString("老板")));
    }

    @Test
    void update_lastBossCannotBeDemoted() throws Exception {
        String body = "{\"roleCode\":\"STAFF\"}";
        mvc.perform(put("/employees/1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.containsString("老板")));
    }
}
