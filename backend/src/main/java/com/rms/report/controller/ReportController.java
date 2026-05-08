package com.rms.report.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.ai.AiGatewayClient;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.R;
import com.rms.cost.entity.TaskCostSummary;
import com.rms.cost.entity.TaskPartsUsage;
import com.rms.cost.mapper.CostSummaryMapper;
import com.rms.cost.mapper.PartsUsageMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.knowledge.service.KnowledgeSearchService;
import com.rms.report.entity.TaskReport;
import com.rms.report.mapper.TaskReportMapper;
import com.rms.report.service.ReportDocService;
import com.rms.task.entity.TaskDiagnosis;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.TaskDiagnosisMapper;
import com.rms.task.service.TaskAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@RestController
@RequestMapping("/reports")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class ReportController {

    private final TaskReportMapper reportMapper;
    private final CostSummaryMapper costMapper;
    private final PartsUsageMapper partsUsageMapper;
    private final AiGatewayClient ai;
    private final TaskAccessService taskAccessService;
    private final ReportDocService docService;
    private final InstrumentMapper instrumentMapper;
    private final TaskDiagnosisMapper diagnosisMapper;
    private final KnowledgeSearchService knowledgeSearchService;

    @GetMapping("/task/{taskId}")
    public R<List<TaskReport>> byTask(@PathVariable Long taskId) {
        taskAccessService.requireCanAccess(taskId);
        LambdaQueryWrapper<TaskReport> qw = new LambdaQueryWrapper<>();
        qw.eq(TaskReport::getTaskId, taskId).orderByDesc(TaskReport::getVersion);
        return R.ok(reportMapper.selectList(qw));
    }

    @PutMapping("/{reportId}")
    public R<TaskReport> updateReport(@PathVariable Long reportId, @RequestBody Map<String, String> body) {
        TaskReport report = requireReport(reportId);
        taskAccessService.requireCanAccess(report.getTaskId());
        String title = body == null ? null : body.get("title");
        String contentMd = body == null ? null : body.get("contentMd");
        if (title != null) {
            if (title.isBlank()) throw BizException.of(400, "报告标题不能为空");
            report.setTitle(title.trim());
        }
        if (contentMd != null) {
            if (contentMd.isBlank()) throw BizException.of(400, "报告内容不能为空");
            report.setContentMd(contentMd);
        }
        report.setEditedAt(LocalDateTime.now());
        reportMapper.updateById(report);
        return R.ok(report);
    }

    @PostMapping("/{reportId}/mark-sent")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<TaskReport> markSent(@PathVariable Long reportId) {
        TaskReport report = requireReport(reportId);
        taskAccessService.requireCanAccess(report.getTaskId());
        report.setSentAt(LocalDateTime.now());
        reportMapper.updateById(report);
        return R.ok(report);
    }

    @GetMapping("/{reportId}/docx")
    public ResponseEntity<byte[]> docx(@PathVariable Long reportId) {
        TaskReport report = requireReport(reportId);
        taskAccessService.requireCanAccess(report.getTaskId());

        byte[] bytes = docService.generateDocx(report);
        String filename = (report.getTitle() == null ? "service-report-" + reportId : report.getTitle())
                + "-v" + (report.getVersion() == null ? 1 : report.getVersion()) + ".docx";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    @Transactional
    @PostMapping("/task/{taskId}/generate")
    public R<TaskReport> generateForTask(@PathVariable Long taskId) {
        ServiceTask task = taskAccessService.requireCanAccess(taskId);

        TaskCostSummary cost = costMapper.selectById(taskId);
        List<TaskPartsUsage> parts = partsUsageMapper.selectList(
                new LambdaQueryWrapper<TaskPartsUsage>().eq(TaskPartsUsage::getTaskId, taskId));
        Instrument instrument = task.getInstrumentId() == null ? null : instrumentMapper.selectById(task.getInstrumentId());
        TaskDiagnosis diagnosis = diagnosisMapper.selectOne(new LambdaQueryWrapper<TaskDiagnosis>()
                .eq(TaskDiagnosis::getTaskId, taskId)
                .last("LIMIT 1"));
        List<KnowledgeSearchService.SearchHit> knowledgeHits = knowledgeSearchService.searchForTask(taskId, 5);

        String ctx = buildTaskContext(task, instrument, cost, parts, diagnosis, knowledgeHits);

        // 调用报告 Agent 起草，知识库命中内容已写入 prompt；失败时使用本地模板降级。
        String title = "维修服务报告 " + task.getTaskNo();
        String content;
        int tokens = 0, latency = 0;
        try {
            Map<String, Object> resp = ai.reportTask(ctx);
            Map<String, Object> data = asMap(resp == null ? null : resp.get("data"));
            String aiTitle = stringValue(data == null ? null : data.get("title"));
            if (!aiTitle.isBlank()) title = aiTitle;
            tokens = asInt(data == null ? null : data.get("tokens"));
            latency = asInt(data == null ? null : data.get("latencyMs"));
            content = renderAiReport(title, data, task, knowledgeHits);
        } catch (Exception e) {
            log.warn("AI 报告生成失败，使用模板降级: {}", e.getMessage());
            content = fallbackReport(title, task, ctx, knowledgeHits);
        }

        // 查最大版本
        int version = reportMapper.selectList(new LambdaQueryWrapper<TaskReport>()
                .eq(TaskReport::getTaskId, taskId).orderByDesc(TaskReport::getVersion).last("LIMIT 1"))
                .stream().findFirst().map(TaskReport::getVersion).orElse(0) + 1;

        TaskReport rep = new TaskReport();
        rep.setTaskId(taskId);
        rep.setReportType(task.getTaskType());
        rep.setTitle(title);
        rep.setContentMd(content);
        rep.setVersion(version);
        rep.setTokens(tokens);
        rep.setLatencyMs(latency);
        rep.setGeneratedAt(LocalDateTime.now());
        reportMapper.insert(rep);
        knowledgeSearchService.markUsed(knowledgeHits);
        return R.ok(rep);
    }

    private String buildTaskContext(ServiceTask task,
                                    Instrument instrument,
                                    TaskCostSummary cost,
                                    List<TaskPartsUsage> parts,
                                    TaskDiagnosis diagnosis,
                                    List<KnowledgeSearchService.SearchHit> knowledgeHits) {
        StringBuilder ctx = new StringBuilder();
        ctx.append("任务号: ").append(task.getTaskNo()).append("\n");
        ctx.append("类型: ").append(task.getTaskType()).append("\n");
        ctx.append("故障描述: ").append(nullToDash(task.getFaultDesc())).append("\n");
        if (instrument != null) {
            ctx.append("仪器: ")
                    .append(joinNonBlank(instrument.getBrand(), instrument.getModel(), instrument.getCategory(), instrument.getSerialNo()))
                    .append("\n");
        }
        if (diagnosis != null) {
            ctx.append("诊断记录:\n");
            if (hasText(diagnosis.getSymptom())) ctx.append(" - 症状: ").append(diagnosis.getSymptom()).append("\n");
            if (hasText(diagnosis.getFinalCause())) ctx.append(" - 最终原因: ").append(diagnosis.getFinalCause()).append("\n");
            if (hasText(diagnosis.getSolution())) ctx.append(" - 解决方案: ").append(diagnosis.getSolution()).append("\n");
            if (hasText(diagnosis.getRecurrenceRisk())) ctx.append(" - 复发风险: ").append(diagnosis.getRecurrenceRisk()).append("\n");
        }
        if (cost != null) {
            ctx.append("成本/工时: ");
            ctx.append("工时 ").append(cost.getTotalHours()).append("h；");
            ctx.append("配件成本 ").append(cost.getPartsCostBear()).append("；");
            ctx.append("总成本 ").append(cost.getTotalCost()).append("\n");
        }
        if (!parts.isEmpty()) {
            ctx.append("更换配件:\n");
            for (TaskPartsUsage p : parts) {
                ctx.append(" - ").append(p.getPartsName()).append(" ×").append(p.getQty()).append("\n");
            }
        }
        if (!knowledgeHits.isEmpty()) {
            ctx.append("\n相关知识库（请优先参考，并在结论中体现依据）:\n")
                    .append(knowledgeSearchService.toPromptBlock(knowledgeHits));
        }
        return ctx.toString();
    }

    @SuppressWarnings("unchecked")
    private String renderAiReport(String title,
                                  Map<String, Object> data,
                                  ServiceTask task,
                                  List<KnowledgeSearchService.SearchHit> knowledgeHits) {
        StringBuilder md = new StringBuilder("# ").append(title).append("\n\n");
        Object rawSections = data == null ? null : data.get("sections");
        if (rawSections instanceof List<?> sections && !sections.isEmpty()) {
            for (Object section : sections) {
                Map<String, Object> s = asMap(section);
                if (s == null) continue;
                String heading = stringValue(s.get("heading"));
                String sectionContent = stringValue(s.get("content"));
                if (heading.isBlank() && sectionContent.isBlank()) continue;
                md.append("## ").append(heading.isBlank() ? "报告内容" : heading).append("\n")
                        .append(sectionContent).append("\n\n");
            }
        } else {
            md.append("## 一、服务概况\n")
                    .append("任务 ").append(task.getTaskNo()).append(" 已完成服务处理。\n\n")
                    .append("## 二、故障分析\n")
                    .append("基于任务记录、成本配件和知识库资料完成分析。\n\n")
                    .append("## 三、处理过程\n")
                    .append("工程师按标准流程诊断、处理并完成校验。\n\n")
                    .append("## 四、测试结果\n")
                    .append("设备恢复正常，满足使用要求。\n\n");
        }
        md.append(knowledgeSearchService.toMarkdownReferences(knowledgeHits));
        return md.toString();
    }

    private String fallbackReport(String title,
                                  ServiceTask task,
                                  String ctx,
                                  List<KnowledgeSearchService.SearchHit> knowledgeHits) {
        return "# " + title + "\n\n" +
                "## 一、服务概况\n" + ctx + "\n" +
                "## 二、故障分析\n工程师到场诊断后定位故障，系统已结合相关知识库资料生成初稿。\n\n" +
                "## 三、处理过程\n按规程更换配件、校验性能。\n\n" +
                "## 四、测试结果\n性能恢复正常。\n" +
                knowledgeSearchService.toMarkdownReferences(knowledgeHits);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : null;
    }

    private int asInt(Object value) {
        if (value instanceof Number number) return number.intValue();
        if (value == null) return 0;
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private String stringValue(Object value) {
        return value == null ? "" : value.toString();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String nullToDash(String value) {
        return hasText(value) ? value : "—";
    }

    private String joinNonBlank(String... values) {
        return java.util.Arrays.stream(values)
                .filter(Objects::nonNull)
                .filter(v -> !v.isBlank())
                .reduce((a, b) -> a + " / " + b)
                .orElse("—");
    }

    private TaskReport requireReport(Long reportId) {
        TaskReport report = reportMapper.selectById(reportId);
        if (report == null) throw BizException.of(404, "报告不存在");
        return report;
    }
}
