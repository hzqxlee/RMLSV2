package com.rms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.inventory.entity.InventoryFlow;
import com.rms.inventory.mapper.InventoryFlowMapper;
import com.rms.procurement.entity.PurchaseRequestItem;
import com.rms.procurement.mapper.PurchaseItemMapper;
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
import static org.junit.jupiter.api.Assertions.*;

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
    @Autowired PurchaseItemMapper itemMapper;
    @Autowired InventoryFlowMapper flowMapper;

    @Test
    void listRequests_returnsSeeded() throws Exception {
        mvc.perform(get("/purchase-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));

        mvc.perform(get("/purchase-requests/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalEstimated").exists());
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
    void parseLink_extractsShoppingFields() throws Exception {
        String body = """
                {
                  "url": "https://item.taobao.com/item.htm?id=123456&title=HP6890%20点火线圈&price=88.50&sellerName=仪器配件店"
                }
                """;
        mvc.perform(post("/purchase-requests/parse-link").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.sourcePlatform").value("TAOBAO"))
                .andExpect(jsonPath("$.data.name").value("HP6890 点火线圈"))
                .andExpect(jsonPath("$.data.estUnitPrice").value(88.50))
                .andExpect(jsonPath("$.data.sourcePrice").value(88.50))
                .andExpect(jsonPath("$.data.spec").value("商品ID: 123456"))
                .andExpect(jsonPath("$.data.sellerName").value("仪器配件店"));
    }

    @Test
    void createRequest_keepsParsedItemSourceFields() throws Exception {
        String body = """
                {
                  "applicantId": 3,
                  "applicantName": "张工",
                  "reqType": "PARTS",
                  "priority": "NORMAL",
                  "reason": "链接解析保存测试",
                  "items": [{
                    "name": "HP6890 点火线圈",
                    "spec": "商品ID: 123456",
                    "qty": 2,
                    "unit": "个",
                    "estUnitPrice": 88.50,
                    "sourcePlatform": "TAOBAO",
                    "sourceUrl": "https://item.taobao.com/item.htm?id=123456",
                    "sourceTitle": "HP6890 点火线圈",
                    "sourcePrice": 88.50,
                    "sellerName": "仪器配件店"
                  }]
                }
                """;
        String resp = mvc.perform(post("/purchase-requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        Long id = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        mvc.perform(get("/purchase-requests/" + id))
                .andExpect(jsonPath("$.data.request.totalEstimated").value(177.00))
                .andExpect(jsonPath("$.data.items[0].sourcePlatform").value("TAOBAO"))
                .andExpect(jsonPath("$.data.items[0].sourceTitle").value("HP6890 点火线圈"))
                .andExpect(jsonPath("$.data.items[0].sourcePrice").value(88.50))
                .andExpect(jsonPath("$.data.items[0].sellerName").value("仪器配件店"));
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
    void paymentInvoiceArrivalAndStock_closeProcurementLoop() throws Exception {
        String body = """
                {
                  "applicantId": 3,
                  "applicantName": "张工",
                  "reqType": "PARTS",
                  "priority": "NORMAL",
                  "reason": "闭环测试",
                  "items": [{"name": "闭环测试配件", "qty": 2, "unit": "个", "estUnitPrice": 100}]
                }
                """;
        String resp = mvc.perform(post("/purchase-requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        Long id = Long.parseLong(resp.replaceAll(".*\"data\":(\\d+).*", "$1"));

        mvc.perform(post("/purchase-requests/" + id + "/review").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(post("/purchase-requests/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(post("/purchase-requests/" + id + "/start-purchase"))
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(post("/purchase-requests/" + id + "/payment").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paidAmount\":176,\"paymentMethod\":\"BANK_TRANSFER\",\"paymentNo\":\"PAY-001\"}"))
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(post("/purchase-requests/" + id + "/invoice").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"invoiceNo\":\"INV-001\",\"invoiceAmount\":176}"))
                .andExpect(jsonPath("$.code").value(0));

        PurchaseRequestItem item = itemMapper.selectOne(new LambdaQueryWrapper<PurchaseRequestItem>()
                .eq(PurchaseRequestItem::getRequestId, id)
                .last("LIMIT 1"));
        assertNotNull(item);

        String arrival = """
                {
                  "remark": "全部到货",
                  "items": [{"itemId": %d, "receivedQty": 2, "actualUnitPrice": 88}]
                }
                """.formatted(item.getId());
        mvc.perform(post("/purchase-requests/" + id + "/arrival").contentType(MediaType.APPLICATION_JSON).content(arrival))
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(get("/purchase-requests/" + id))
                .andExpect(jsonPath("$.data.request.status").value("ARRIVED"))
                .andExpect(jsonPath("$.data.request.totalActual").value(176.00))
                .andExpect(jsonPath("$.data.request.paidAmount").value(176.00))
                .andExpect(jsonPath("$.data.request.invoiceNo").value("INV-001"));

        mvc.perform(post("/purchase-requests/" + id + "/stock"))
                .andExpect(jsonPath("$.code").value(0));

        PurchaseRequestItem stockedItem = itemMapper.selectById(item.getId());
        assertNotNull(stockedItem.getPartsId());
        assertEquals(0, stockedItem.getReceivedQty().compareTo(new java.math.BigDecimal("2.00")));
        assertEquals(0, stockedItem.getActualUnitPrice().compareTo(new java.math.BigDecimal("88.00")));
        Long flowCount = flowMapper.selectCount(new LambdaQueryWrapper<InventoryFlow>()
                .eq(InventoryFlow::getPurchaseRequestId, id)
                .eq(InventoryFlow::getFlowType, "IN"));
        assertTrue(flowCount != null && flowCount > 0);

        mvc.perform(get("/purchase-requests/" + id))
                .andExpect(jsonPath("$.data.request.status").value("STOCKED"))
                .andExpect(jsonPath("$.data.items[0].partsId").isNumber());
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
