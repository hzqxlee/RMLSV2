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
 * 采购 3 级审批流测试。状态机:
 *
 * <pre>
 *   PENDING_REVIEW(提交)
 *     → PENDING_APPROVAL(老板审核)
 *       → APPROVED(老板批准)  OR  REJECTED(老板驳回)
 *         → PURCHASING(开始采购)
 *           → STOCKED(收货入库)
 * </pre>
 *
 * <p>seed 数据:
 *   <ul>
 *     <li>PR 1 / PR 2 → PENDING_APPROVAL(测 approve/reject)</li>
 *     <li>PR 3 → APPROVED(测 start-purchase)</li>
 *     <li>PR 4 → STOCKED(测终态)</li>
 *   </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
@Transactional
class ProcurementFlowTests {

    @Autowired MockMvc mvc;

    @Test
    void listRequests_returnsSeeded() throws Exception {
        mvc.perform(get("/purchase-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));
    }

    @Test
    void create_newRequest_startsAsPendingReview() throws Exception {
        String body = "{\"applicantId\":3,\"applicantName\":\"张工\",\"reqType\":\"PARTS\"," +
                "\"priority\":\"NORMAL\",\"reason\":\"测试物料申请\"," +
                "\"items\":[{\"name\":\"测试配件\",\"qty\":1,\"estUnitPrice\":100}]}";
        String resp = mvc.perform(post("/purchase-requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        Long id = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        mvc.perform(get("/purchase-requests/" + id))
                .andExpect(jsonPath("$.data.request.status").value("PENDING_REVIEW"));
    }

    @Test
    void review_pendingToApproval() throws Exception {
        // 新建一条避免干扰 seed 数据
        String body = "{\"applicantId\":3,\"applicantName\":\"张工\",\"reqType\":\"PARTS\"," +
                "\"priority\":\"NORMAL\",\"reason\":\"review 测试\"," +
                "\"items\":[{\"name\":\"X\",\"qty\":1,\"estUnitPrice\":50}]}";
        String resp = mvc.perform(post("/purchase-requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        Long id = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        mvc.perform(post("/purchase-requests/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"审核通过\"}"))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/purchase-requests/" + id))
                .andExpect(jsonPath("$.data.request.status").value("PENDING_APPROVAL"));
    }

    @Test
    void approve_fromPendingApproval() throws Exception {
        // seed PR 1/2 状态是 PENDING_APPROVAL
        mvc.perform(post("/purchase-requests/1/approve").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意采购\"}"))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/purchase-requests/1"))
                .andExpect(jsonPath("$.data.request.status").value("APPROVED"));
    }

    @Test
    void approve_fromPendingReview_rejected() throws Exception {
        // 不能跳过 review 直接 approve
        String body = "{\"applicantId\":3,\"applicantName\":\"张工\",\"reqType\":\"PARTS\"," +
                "\"priority\":\"NORMAL\",\"reason\":\"skip review 测试\"," +
                "\"items\":[{\"name\":\"X\",\"qty\":1,\"estUnitPrice\":50}]}";
        String resp = mvc.perform(post("/purchase-requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        Long id = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        mvc.perform(post("/purchase-requests/" + id + "/approve").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void reject_fromPendingApproval_marksRejected() throws Exception {
        mvc.perform(post("/purchase-requests/2/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"预算不足\"}"))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/purchase-requests/2"))
                .andExpect(jsonPath("$.data.request.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.request.rejectReason").value("预算不足"));
    }

    @Test
    void startPurchase_fromApproved_movesToPurchasing() throws Exception {
        // seed PR 3 状态是 APPROVED
        mvc.perform(post("/purchase-requests/3/start-purchase"))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/purchase-requests/3"))
                .andExpect(jsonPath("$.data.request.status").value("PURCHASING"));
    }

    @Test
    void tracking_onlyWorksInPurchasing() throws Exception {
        // seed PR 1 是 PENDING_APPROVAL,不能设物流
        mvc.perform(post("/purchase-requests/1/tracking").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courierCompany\":\"SF\",\"trackingNo\":\"SF123\",\"receiverPhone\":\"13800000001\"}"))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void fullHappyPath_newToStocked() throws Exception {
        // 1. 申请
        String body = "{\"applicantId\":3,\"applicantName\":\"张工\",\"reqType\":\"PARTS\"," +
                "\"priority\":\"NORMAL\",\"reason\":\"端到端测试\"," +
                "\"items\":[{\"name\":\"X\",\"qty\":1,\"estUnitPrice\":100}]}";
        String resp = mvc.perform(post("/purchase-requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        Long id = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        // 2. 审核
        mvc.perform(post("/purchase-requests/" + id + "/review").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(0));
        // 3. 批准
        mvc.perform(post("/purchase-requests/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(0));
        // 4. 开始采购
        mvc.perform(post("/purchase-requests/" + id + "/start-purchase"))
                .andExpect(jsonPath("$.code").value(0));
        // 5. 填物流
        mvc.perform(post("/purchase-requests/" + id + "/tracking").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courierCompany\":\"SF\",\"trackingNo\":\"SF999\",\"receiverPhone\":\"13800000001\"}"))
                .andExpect(jsonPath("$.code").value(0));
        // 6. 入库
        mvc.perform(post("/purchase-requests/" + id + "/stock"))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/purchase-requests/" + id))
                .andExpect(jsonPath("$.data.request.status").value("STOCKED"))
                .andExpect(jsonPath("$.data.request.courierCompany").value("SF"))
                .andExpect(jsonPath("$.data.request.trackingNo").value("SF999"));
    }

    @Test
    void rejected_isTerminal_cannotApproveAgain() throws Exception {
        mvc.perform(post("/purchase-requests/2/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"不同意\"}"))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(post("/purchase-requests/2/approve").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(400));
    }
}
