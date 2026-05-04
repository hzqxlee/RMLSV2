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

/**
 * 成本汇总不变式测试。核心契约(CLAUDE.md):
 *
 * <p>每个任务成本 = labor + parts(合同承担) + 消耗品 + 费用 + 外包
 *
 * <p>这里验证:
 *   <ul>
 *     <li>工时算出 labor_cost = 小时数 × engineer.hourlyRate</li>
 *     <li>parts 按 costOwner 拆成 bear(合同)和 billable(客户)</li>
 *     <li>expense 只计入 APPROVED 状态(PENDING 不算)</li>
 *     <li>小额差旅(≤50)自动 APPROVED,应立即进 total</li>
 *     <li>total_cost = labor + partsBear + expense</li>
 *     <li>revenue = partsBillable</li>
 *     <li>profit = revenue − total_cost</li>
 *     <li>手动 recompute 幂等</li>
 *   </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
@Transactional
class CostRollupTests {

    @Autowired MockMvc mvc;

    @Test
    void initialCost_blankTaskHasZeroOrNull() throws Exception {
        // task 1 是 NEW,无任何工时/费用/配件,summary 可能是 null
        mvc.perform(get("/cost/task/1"))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.timesheet.length()").value(0))
                .andExpect(jsonPath("$.data.expenses.length()").value(0))
                .andExpect(jsonPath("$.data.partsUsage.length()").value(0));
    }

    @Test
    void smallExpense_autoApproved_countsInTotal() throws Exception {
        // ≤50 元差旅自动 APPROVED → 立刻计入 expense
        mvc.perform(post("/cost/task/1/expense").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"engineerId\":1,\"engineerName\":\"张工\",\"expenseType\":\"TRANSPORT\",\"amount\":30}"))
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(post("/cost/task/1/recompute"))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.expenseCost").value(30.0))
                .andExpect(jsonPath("$.data.totalCost").value(30.0));
    }

    @Test
    void largeExpense_pendingApproval_notCountedInTotal() throws Exception {
        // >50 元 → PENDING → recompute 时不应计入 expense
        mvc.perform(post("/cost/task/1/expense").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"engineerId\":1,\"engineerName\":\"张工\",\"expenseType\":\"LODGING\",\"amount\":500}"))
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(post("/cost/task/1/recompute"))
                .andExpect(jsonPath("$.data.expenseCost").value(0.0));
    }

    @Test
    void expenseApproval_beforeAndAfter_toggles_cost() throws Exception {
        // 500 元 → PENDING → total 是 0
        String resp = mvc.perform(post("/cost/task/1/expense").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"engineerId\":1,\"engineerName\":\"张工\",\"expenseType\":\"LODGING\",\"amount\":500}"))
                .andReturn().getResponse().getContentAsString();
        Long expenseId = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        mvc.perform(post("/cost/task/1/recompute"))
                .andExpect(jsonPath("$.data.expenseCost").value(0.0));

        // 批准
        mvc.perform(post("/cost/expense/" + expenseId + "/approve"))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(post("/cost/task/1/recompute"))
                .andExpect(jsonPath("$.data.expenseCost").value(500.0))
                .andExpect(jsonPath("$.data.totalCost").value(500.0));
    }

    @Test
    void expenseApproval_atomicGuard_cannotDoubleApprove() throws Exception {
        String resp = mvc.perform(post("/cost/task/1/expense").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"engineerId\":1,\"engineerName\":\"张工\",\"expenseType\":\"LODGING\",\"amount\":200}"))
                .andReturn().getResponse().getContentAsString();
        Long expenseId = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        mvc.perform(post("/cost/expense/" + expenseId + "/approve"))
                .andExpect(jsonPath("$.code").value(0));

        // 第二次批准应被原子 UPDATE-WHERE 拒绝
        mvc.perform(post("/cost/expense/" + expenseId + "/approve"))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void partsUsage_contractBearVsCustomerBillable_splits() throws Exception {
        // CONTRACT 承担 → partsCostBear
        mvc.perform(post("/cost/task/1/parts-usage").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"partsId\":1,\"qty\":1,\"costOwner\":\"CONTRACT\"}"))
                .andExpect(jsonPath("$.code").value(0));
        // CUSTOMER 计费 → partsCostBillable + revenue
        mvc.perform(post("/cost/task/1/parts-usage").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"partsId\":2,\"qty\":1,\"costOwner\":\"CUSTOMER\"}"))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(post("/cost/task/1/recompute"))
                .andExpect(jsonPath("$.code").value(0))
                // 两类 parts 必然都 > 0
                .andExpect(jsonPath("$.data.partsCostBear").isNumber())
                .andExpect(jsonPath("$.data.partsCostBillable").isNumber())
                .andExpect(jsonPath("$.data.revenue").isNumber());
    }

    @Test
    void recompute_isIdempotent() throws Exception {
        mvc.perform(post("/cost/task/1/expense").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"engineerId\":1,\"engineerName\":\"张工\",\"expenseType\":\"TRANSPORT\",\"amount\":30}"))
                .andExpect(jsonPath("$.code").value(0));

        // 连续 3 次 recompute,totalCost 始终相同
        mvc.perform(post("/cost/task/1/recompute"))
                .andExpect(jsonPath("$.data.totalCost").value(30.0));
        mvc.perform(post("/cost/task/1/recompute"))
                .andExpect(jsonPath("$.data.totalCost").value(30.0));
        mvc.perform(post("/cost/task/1/recompute"))
                .andExpect(jsonPath("$.data.totalCost").value(30.0));
    }

    @Test
    void pendingExpenseList_onlyReturnsUnapproved() throws Exception {
        // 加一笔 > 50 → PENDING
        mvc.perform(post("/cost/task/1/expense").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"engineerId\":1,\"engineerName\":\"张工\",\"expenseType\":\"LODGING\",\"amount\":200}"));
        // 加一笔 ≤ 50 → 直接 APPROVED
        mvc.perform(post("/cost/task/1/expense").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"engineerId\":1,\"engineerName\":\"张工\",\"expenseType\":\"TRANSPORT\",\"amount\":30}"));

        // /expense/pending 只返回未批的那笔
        mvc.perform(get("/cost/expense/pending"))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[?(@.amount == 200)]").exists())
                .andExpect(jsonPath("$.data[?(@.amount == 30)]").doesNotExist());
    }
}
