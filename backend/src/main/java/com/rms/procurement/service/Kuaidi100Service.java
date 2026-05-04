package com.rms.procurement.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rms.common.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * 快递100 实时查询 API 封装。
 * 业务方调 {@link #query(String, String)}，返回 nu/state/data 节点；不做缓存。
 * 如果配置项 {@code kuaidi100.enabled=false}（私有部署无外网时），直接抛 BizException 提示关闭，前端回退为只显示单号。
 */
@Slf4j
@Service
public class Kuaidi100Service {

    @Value("${kuaidi100.enabled:true}") private boolean enabled;
    @Value("${kuaidi100.base-url:https://poll.kuaidi100.com/poll/query.do}") private String baseUrl;
    @Value("${kuaidi100.key:}") private String key;
    @Value("${kuaidi100.customer:}") private String customer;

    private final RestTemplate http = new RestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();

    public static class Result {
        public String nu;              // 单号
        public String com;             // 承运商 code
        public String state;           // 0 在途 / 1 已揽收 / 2 疑难 / 3 已签收 / 4 退签 / 5 同城 / 6 退回 / 7 转单 / 14 拒签
        public Integer ischeck;        // 0 未签收 / 1 已签收
        public List<Node> data = List.of();
    }

    public static class Node {
        public String time;     // 2026-04-18 10:20:00
        public String ftime;    // 友好格式
        public String context;  // 描述
        public String status;   // 可选：英文状态标签
        public String areaName; // 地名
    }

    public Result query(String courierCode, String trackingNo, String phone) {
        if (!enabled) throw BizException.of(503, "物流查询未启用（私有部署模式）");
        if (courierCode == null || courierCode.isBlank()) throw BizException.of(400, "承运商不能为空");
        if (trackingNo == null || trackingNo.isBlank()) throw BizException.of(400, "快递单号不能为空");
        // "other" 是前端本地占位，快递100 没有这个 code
        if ("other".equalsIgnoreCase(courierCode)) throw BizException.of(400, "承运商选了\"其他\"，无法自动查询，请改选具体承运商");

        try {
            // 顺丰等承运商强制要求发件人/收件人手机（尾号 4 位即可）校验
            String phonePart = phone == null ? "" : phone.trim();
            String paramJson = "{\"com\":\"" + courierCode + "\",\"num\":\"" + trackingNo + "\",\"phone\":\"" + phonePart + "\",\"from\":\"\",\"to\":\"\",\"resultv2\":\"4\"}";
            String sign = md5Upper(paramJson + key + customer);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("customer", customer);
            form.add("sign", sign);
            form.add("param", paramJson);

            ResponseEntity<String> resp = http.postForEntity(baseUrl, new HttpEntity<>(form, headers), String.class);
            JsonNode root = mapper.readTree(resp.getBody());

            // 错误响应：{"message":"没有这个公司","status":"400"} 之类，没有 data 字段
            String message = root.path("message").asText("");
            if (root.has("returnCode") || (!root.has("data") && !"ok".equalsIgnoreCase(message))) {
                throw BizException.of(502, "快递100 返回：" + (message.isBlank() ? root.toString() : message));
            }

            Result r = new Result();
            r.nu = root.path("nu").asText(null);
            r.com = root.path("com").asText(courierCode);
            r.state = root.path("state").asText(null);
            r.ischeck = root.path("ischeck").isMissingNode() ? null : root.path("ischeck").asInt(0);
            List<Node> nodes = new ArrayList<>();
            JsonNode data = root.path("data");
            if (data.isArray()) {
                for (JsonNode n : data) {
                    Node node = new Node();
                    node.time = n.path("time").asText(null);
                    node.ftime = n.path("ftime").asText(null);
                    node.context = n.path("context").asText(null);
                    node.status = n.path("status").asText(null);
                    node.areaName = n.path("areaName").asText(null);
                    nodes.add(node);
                }
            }
            r.data = nodes;
            return r;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("kuaidi100 query failed: com={} num={} msg={}", courierCode, trackingNo, e.getMessage());
            throw BizException.of(502, "物流查询失败：" + e.getMessage());
        }
    }

    private static String md5Upper(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : d) {
                sb.append(String.format("%02X", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
