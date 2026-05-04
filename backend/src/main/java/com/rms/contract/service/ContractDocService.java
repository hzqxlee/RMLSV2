package com.rms.contract.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.admin.entity.SysParam;
import com.rms.admin.mapper.SysParamMapper;
import com.rms.common.BizException;
import com.rms.contract.entity.Contract;
import com.rms.contract.entity.ContractTemplate;
import com.rms.contract.mapper.ContractTemplateMapper;
import com.rms.customer.entity.Customer;
import com.rms.customer.mapper.CustomerMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 合同初稿 Word 生成。用 Apache POI 直接拼 .docx（无模板文件依赖）。
 * 后续可引入带占位符的 .docx 模板替换方案做更精致的排版。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContractDocService {

    private final CustomerMapper customerMapper;
    private final ContractTemplateMapper templateMapper;
    private final SysParamMapper paramMapper;

    public byte[] generateDraftDocx(Contract c) {
        if (c.getCustomerId() == null) throw BizException.of(400, "客户不能为空");
        Customer customer = customerMapper.selectById(c.getCustomerId());
        if (customer == null) throw BizException.of(404, "客户不存在");

        ContractTemplate template = c.getTemplateId() == null ? null : templateMapper.selectById(c.getTemplateId());

        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // 标题
            title(doc, typeTitle(c.getContractType()));

            // 甲方/乙方
            sectionHeading(doc, "一、合同双方");
            kv(doc, "甲方（委托方）", customer.getName());
            kv(doc, "  统一社会信用代码", nullTo(customer.getCreditCode(), "__________________"));
            kv(doc, "  住所地", nullTo(customer.getAddress(), "__________________"));
            kv(doc, "乙方（服务方）", partyB("party_b.name", "【我方公司名称，请在系统管理配置】"));
            kv(doc, "  统一社会信用代码", partyB("party_b.credit_code", "__________________"));
            kv(doc, "  住所地", partyB("party_b.address", "【我方地址，请在系统管理配置】"));
            kv(doc, "  法定代表人", partyB("party_b.legal_person", "__________"));
            kv(doc, "  联系电话", partyB("party_b.contact_phone", "__________"));

            // 合同主要条款
            sectionHeading(doc, "二、合同标的与金额");
            para(doc, "根据双方协商，甲乙双方就仪器" + typeDesc(c.getContractType()) + "事宜达成如下约定。");
            kv(doc, "合同类型", typeTitle(c.getContractType()));
            kv(doc, "合同金额", fmtAmount(c.getAmount()) + "（大写：" + toChineseMoney(c.getAmount()) + "）");
            kv(doc, "合同期限", fmtDate(c.getStartDate()) + " 至 " + fmtDate(c.getEndDate()));
            kv(doc, "报告周期", cycleLabel(c.getReportCycle()));

            // 服务范围：优先模板内容；否则用类型默认文案
            sectionHeading(doc, "三、服务范围");
            if (template != null && StringUtils.hasText(template.getName())) {
                para(doc, "（合同模板：" + template.getName() + "）");
            }
            String scope = template != null && StringUtils.hasText(template.getServiceScope())
                    ? template.getServiceScope()
                    : defaultScope(c.getContractType());
            for (String line : scope.split("\\r?\\n")) {
                String t = line.trim();
                if (!t.isEmpty()) para(doc, t);
            }

            // 付款条款：合同已填 > 模板默认 > 硬兜底
            sectionHeading(doc, "四、付款方式");
            String payment = StringUtils.hasText(c.getPaymentTerms()) ? c.getPaymentTerms()
                    : (template != null && StringUtils.hasText(template.getPaymentTermsDefault()))
                        ? template.getPaymentTermsDefault()
                        : "合同签订后 30 日内甲方支付合同金额的 50%；年中（或验收后）支付 40%；质保期满后支付 10% 尾款。";
            para(doc, payment);

            // 其他条款
            sectionHeading(doc, "五、违约责任与争议解决");
            para(doc, "1. 任何一方违反本合同约定，应承担相应违约责任。");
            para(doc, "2. 因本合同产生的争议，双方协商解决；协商不成的，提交合同签订地人民法院诉讼解决。");

            // 备注与签字
            if (StringUtils.hasText(c.getRemark())) {
                sectionHeading(doc, "六、补充约定");
                para(doc, c.getRemark());
            }

            sectionHeading(doc, "七、合同生效");
            para(doc, "本合同一式两份，甲乙双方各执一份，经双方签字盖章后生效。");

            // 签字区
            para(doc, "");
            signature(doc, customer.getName());

            // 页脚
            XWPFParagraph foot = doc.createParagraph();
            foot.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun fr = foot.createRun();
            fr.setFontSize(9);
            fr.setColor("888888");
            fr.setText("由 RMSV2 系统自动生成初稿 · 生成时间 " + LocalDate.now().format(DateTimeFormatter.ISO_DATE) + " · 需人工审核后方可使用");

            doc.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("docx generation failed", e);
            throw BizException.of(500, "Word 生成失败: " + e.getMessage());
        }
    }

    // ── private helpers ────────────────────────────────

    private void title(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(ParagraphAlignment.CENTER);
        p.setSpacingAfter(240);
        XWPFRun r = p.createRun();
        r.setBold(true); r.setFontSize(20);
        r.setText(text);
    }

    private void sectionHeading(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(200); p.setSpacingAfter(80);
        XWPFRun r = p.createRun();
        r.setBold(true); r.setFontSize(13);
        r.setText(text);
    }

    private void para(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setIndentationFirstLine(480);
        XWPFRun r = p.createRun();
        r.setFontSize(11);
        r.setText(text);
    }

    private void kv(XWPFDocument doc, String k, String v) {
        XWPFParagraph p = doc.createParagraph();
        p.setIndentationLeft(240);
        XWPFRun kr = p.createRun();
        kr.setFontSize(11); kr.setText(k + "：");
        XWPFRun vr = p.createRun();
        vr.setFontSize(11); vr.setBold(true);
        vr.setText(v == null ? "__________________" : v);
    }

    private void signature(XWPFDocument doc, String customerName) {
        XWPFTable t = doc.createTable(3, 2);
        t.setWidth("100%");
        t.getRow(0).getCell(0).setText("甲方（盖章）：" + customerName);
        t.getRow(0).getCell(1).setText("乙方（盖章）：" + partyB("party_b.name", ""));
        t.getRow(1).getCell(0).setText("授权代表：");
        t.getRow(1).getCell(1).setText("授权代表：");
        t.getRow(2).getCell(0).setText("签订日期：______________");
        t.getRow(2).getCell(1).setText("签订日期：______________");
    }

    private String defaultScope(String t) {
        return switch (t == null ? "" : t) {
            case "AMC" -> """
                    1. 乙方负责甲方指定仪器的年度维保服务，包括：定期巡检、预防性维护（PM）、故障维修。
                    2. 合同期内所有合同内仪器的故障维修人工费、配件费由乙方承担（消耗性耗材除外，耗材清单另附）。
                    3. 乙方承诺的响应时效（SLA）详见附件《服务级别协议》。
                    4. 巡检/PM 频次按合同附件《服务计划表》执行。""";
            case "REPAIR" -> """
                    1. 乙方按次为甲方提供仪器故障维修服务。
                    2. 维修费用含人工费、配件费、差旅费，按实际发生量结算。
                    3. 维修完成后乙方出具维修报告并由甲方签字验收。""";
            case "RELOCATION" -> """
                    1. 乙方负责甲方指定仪器的搬迁服务，包括：拆卸、包装、运输、重新安装与调试。
                    2. 搬迁过程中因乙方原因造成的仪器损坏由乙方负责修复或赔偿。
                    3. 搬迁后乙方出具验收报告，甲方现场签字确认。""";
            default -> "1. 具体服务内容详见双方约定。";
        };
    }

    private String typeTitle(String t) {
        return switch (t == null ? "" : t) {
            case "AMC" -> "仪器年度维保服务合同";
            case "REPAIR" -> "仪器维修服务合同";
            case "RELOCATION" -> "仪器搬迁服务合同";
            default -> "仪器服务合同";
        };
    }

    private String typeDesc(String t) {
        return switch (t == null ? "" : t) {
            case "AMC" -> "年度维保服务";
            case "REPAIR" -> "维修服务";
            case "RELOCATION" -> "搬迁服务";
            default -> "服务";
        };
    }

    private String cycleLabel(String c) {
        return switch (c == null ? "" : c) {
            case "MONTHLY" -> "月报";
            case "QUARTERLY" -> "季报";
            case "SEMI_ANNUAL" -> "半年报";
            case "ANNUAL" -> "年报";
            case "NONE" -> "无需出具";
            default -> c;
        };
    }

    private String fmtAmount(BigDecimal a) {
        if (a == null) return "__________";
        return "人民币 " + a.toPlainString() + " 元";
    }

    private String fmtDate(LocalDate d) {
        return d == null ? "__________" : d.format(DateTimeFormatter.ISO_DATE);
    }

    private String nullTo(String v, String fb) { return StringUtils.hasText(v) ? v : fb; }

    /** 从 sys_param 读乙方信息；未配置或为空则返回占位符。 */
    private String partyB(String key, String fallback) {
        SysParam p = paramMapper.selectOne(
                new LambdaQueryWrapper<SysParam>().eq(SysParam::getParamKey, key).last("LIMIT 1"));
        if (p == null || !StringUtils.hasText(p.getParamValue())) return fallback;
        return p.getParamValue();
    }

    private static final String[] CN_DIGITS = {"零","壹","贰","叁","肆","伍","陆","柒","捌","玖"};
    private static final String[] CN_UNITS_INT = {"元","拾","佰","仟","万","拾","佰","仟","亿"};

    /** 金额转中文大写（简化版，最大到亿位）。 */
    private String toChineseMoney(BigDecimal amount) {
        if (amount == null) return "____";
        long whole = amount.longValue();
        int cents = amount.subtract(new BigDecimal(whole)).movePointRight(2).intValue();
        StringBuilder sb = new StringBuilder();
        String s = String.valueOf(whole);
        int len = s.length();
        boolean lastZero = false;
        for (int i = 0; i < len; i++) {
            int d = s.charAt(i) - '0';
            int unitIdx = len - 1 - i;
            if (unitIdx >= CN_UNITS_INT.length) continue;
            if (d == 0) { lastZero = true; continue; }
            if (lastZero) sb.append("零");
            sb.append(CN_DIGITS[d]).append(CN_UNITS_INT[unitIdx]);
            lastZero = false;
        }
        if (sb.length() == 0) sb.append("零元");
        if (cents == 0) sb.append("整");
        else {
            int jiao = cents / 10, fen = cents % 10;
            if (jiao > 0) sb.append(CN_DIGITS[jiao]).append("角");
            if (fen > 0) sb.append(CN_DIGITS[fen]).append("分");
        }
        return sb.toString();
    }
}
