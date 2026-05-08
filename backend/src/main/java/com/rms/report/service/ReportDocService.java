package com.rms.report.service;

import com.rms.customer.entity.Customer;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.report.entity.TaskReport;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportDocService {

    private final ServiceTaskMapper taskMapper;
    private final CustomerMapper customerMapper;
    private final InstrumentMapper instrumentMapper;
    private final EngineerMapper engineerMapper;

    public byte[] generateDocx(TaskReport report) {
        ServiceTask task = taskMapper.selectById(report.getTaskId());
        Customer customer = task == null || task.getCustomerId() == null ? null : customerMapper.selectById(task.getCustomerId());
        Instrument instrument = task == null || task.getInstrumentId() == null ? null : instrumentMapper.selectById(task.getInstrumentId());
        Engineer engineer = task == null || task.getPrimaryEngineerId() == null ? null : engineerMapper.selectById(task.getPrimaryEngineerId());

        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            title(doc, nullTo(report.getTitle(), "服务报告"));
            sectionHeading(doc, "一、基础信息");
            kv(doc, "任务号", task == null ? "" : task.getTaskNo());
            kv(doc, "任务类型", task == null ? "" : task.getTaskType());
            kv(doc, "客户", customer == null ? "" : customer.getName());
            kv(doc, "仪器", instrumentLabel(instrument));
            kv(doc, "主修工程师", engineer == null ? "" : engineer.getRealName());
            kv(doc, "报告版本", "v" + nullTo(report.getVersion(), 1));
            kv(doc, "生成时间", report.getGeneratedAt() == null ? "" : report.getGeneratedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));

            sectionHeading(doc, "二、报告内容");
            markdown(doc, report.getContentMd());

            XWPFParagraph foot = doc.createParagraph();
            foot.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun run = foot.createRun();
            run.setFontFamily("Microsoft YaHei");
            run.setFontSize(9);
            run.setColor("888888");
            run.setText("由 RMSV2 系统自动生成 · " + LocalDate.now().format(DateTimeFormatter.ISO_DATE) + " · 请人工复核后发送客户");

            doc.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("report docx generation failed", e);
            throw com.rms.common.BizException.of(500, "报告 Word 生成失败: " + e.getMessage());
        }
    }

    private void markdown(XWPFDocument doc, String md) {
        if (md == null || md.isBlank()) {
            para(doc, "暂无报告内容。");
            return;
        }
        for (String raw : md.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("### ")) {
                minorHeading(doc, line.substring(4).trim());
            } else if (line.startsWith("## ")) {
                sectionHeading(doc, line.substring(3).trim());
            } else if (line.startsWith("# ")) {
                minorHeading(doc, line.substring(2).trim());
            } else if (line.startsWith("- ")) {
                bullet(doc, line.substring(2).trim());
            } else if (line.startsWith("> ")) {
                quote(doc, line.substring(2).trim());
            } else {
                para(doc, line);
            }
        }
    }

    private void title(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(ParagraphAlignment.CENTER);
        p.setSpacingAfter(240);
        XWPFRun r = run(p, 20);
        r.setBold(true);
        r.setText(text);
    }

    private void sectionHeading(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(180);
        p.setSpacingAfter(80);
        XWPFRun r = run(p, 13);
        r.setBold(true);
        r.setText(text);
    }

    private void minorHeading(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(120);
        p.setSpacingAfter(60);
        XWPFRun r = run(p, 12);
        r.setBold(true);
        r.setText(text);
    }

    private void kv(XWPFDocument doc, String key, String value) {
        XWPFParagraph p = doc.createParagraph();
        p.setIndentationLeft(240);
        XWPFRun kr = run(p, 11);
        kr.setText(key + ": ");
        XWPFRun vr = run(p, 11);
        vr.setBold(true);
        vr.setText(nullTo(value, ""));
    }

    private void para(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setIndentationFirstLine(480);
        p.setSpacingAfter(60);
        run(p, 11).setText(text);
    }

    private void bullet(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setIndentationLeft(480);
        p.setSpacingAfter(60);
        run(p, 11).setText("- " + text);
    }

    private void quote(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setIndentationLeft(480);
        p.setSpacingAfter(60);
        XWPFRun r = run(p, 11);
        r.setItalic(true);
        r.setColor("666666");
        r.setText(text);
    }

    private XWPFRun run(XWPFParagraph p, int size) {
        XWPFRun r = p.createRun();
        r.setFontFamily("Microsoft YaHei");
        r.setFontSize(size);
        return r;
    }

    private String instrumentLabel(Instrument instrument) {
        if (instrument == null) return "";
        String name = nullTo(instrument.getInstrumentName(), "").trim();
        String brandModel = (nullTo(instrument.getBrand(), "") + " " + nullTo(instrument.getModel(), "")).trim();
        String serial = nullTo(instrument.getSerialNo(), "").trim();
        String label = !name.isEmpty() ? name : brandModel;
        return serial.isEmpty() ? label : label + " / SN: " + serial;
    }

    private String nullTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private Integer nullTo(Integer value, Integer fallback) {
        return value == null ? fallback : value;
    }
}
