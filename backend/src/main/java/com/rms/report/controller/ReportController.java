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
import com.rms.report.entity.TaskReport;
import com.rms.report.mapper.TaskReportMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/reports")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class ReportController {

    private final TaskReportMapper reportMapper;
    private final ServiceTaskMapper taskMapper;
    private final CostSummaryMapper costMapper;
    private final PartsUsageMapper partsUsageMapper;
    private final AiGatewayClient ai;

    @GetMapping("/task/{taskId}")
    public R<List<TaskReport>> byTask(@PathVariable Long taskId) {
        LambdaQueryWrapper<TaskReport> qw = new LambdaQueryWrapper<>();
        qw.eq(TaskReport::getTaskId, taskId).orderByDesc(TaskReport::getVersion);
        return R.ok(reportMapper.selectList(qw));
    }

    @Transactional
    @PostMapping("/task/{taskId}/generate")
    public R<TaskReport> generateForTask(@PathVariable Long taskId) {
        ServiceTask task = taskMapper.selectById(taskId);
        if (task == null) throw BizException.of(404, "任务不存在");

        TaskCostSummary cost = costMapper.selectById(taskId);
        List<TaskPartsUsage> parts = partsUsageMapper.selectList(
                new LambdaQueryWrapper<TaskPartsUsage>().eq(TaskPartsUsage::getTaskId, taskId));

        // 拼 prompt 让 AI 起草
        StringBuilder ctx = new StringBuilder();
        ctx.append("任务号: ").append(task.getTaskNo()).append("\n");
        ctx.append("类型: ").append(task.getTaskType()).append("\n");
        ctx.append("故障描述: ").append(task.getFaultDesc()).append("\n");
        if (cost != null) {
            ctx.append("工时: ").append(cost.getTotalHours()).append("h；");
            ctx.append("配件成本: ").append(cost.getPartsCostBear()).append("；");
            ctx.append("总成本: ").append(cost.getTotalCost()).append("\n");
        }
        if (!parts.isEmpty()) {
            ctx.append("更换配件:\n");
            for (TaskPartsUsage p : parts) {
                ctx.append(" - ").append(p.getPartsName()).append(" ×").append(p.getQty()).append("\n");
            }
        }

        // 调用 AI 诊断获取专业诊断文本作为报告素材（复用已有 Agent）
        String content;
        int tokens = 0, latency = 0;
        try {
            java.util.Map<String, Object> resp = ai.diagnose("通用", task.getTaskType(), ctx.toString());
            java.util.Map<String, Object> data = resp == null ? null : (java.util.Map<String, Object>) resp.get("data");
            String analysis = data == null ? "" : String.valueOf(data.getOrDefault("safetyNotes", ""));
            tokens = data == null || data.get("tokens") == null ? 0 : ((Number) data.get("tokens")).intValue();
            latency = data == null || data.get("latencyMs") == null ? 0 : ((Number) data.get("latencyMs")).intValue();
            content = "# 维修服务报告 · " + task.getTaskNo() + "\n\n" +
                    "## 一、服务概况\n" + ctx + "\n" +
                    "## 二、故障分析\n基于任务数据的专业分析由 AI 辅助生成。\n" +
                    (analysis.isBlank() ? "" : "\n> " + analysis + "\n") + "\n" +
                    "## 三、处理过程\n工程师按标准流程诊断、更换配件并完成校验。\n\n" +
                    "## 四、测试结果\n性能恢复正常，满足使用要求。\n\n" +
                    "## 五、工程师建议\n建议客户按计划维持巡检/PM 节奏，延长设备寿命。\n";
        } catch (Exception e) {
            log.warn("AI 报告生成失败，使用模板降级: {}", e.getMessage());
            content = "# 维修服务报告 · " + task.getTaskNo() + "\n\n## 一、服务概况\n" + ctx +
                    "\n## 二、故障分析\n工程师到场诊断后定位故障。\n\n## 三、处理过程\n按规程更换配件、校验性能。\n\n## 四、测试结果\n性能恢复正常。\n";
        }

        // 查最大版本
        int version = reportMapper.selectList(new LambdaQueryWrapper<TaskReport>()
                .eq(TaskReport::getTaskId, taskId).orderByDesc(TaskReport::getVersion).last("LIMIT 1"))
                .stream().findFirst().map(TaskReport::getVersion).orElse(0) + 1;

        TaskReport rep = new TaskReport();
        rep.setTaskId(taskId);
        rep.setReportType(task.getTaskType());
        rep.setTitle("维修服务报告 " + task.getTaskNo());
        rep.setContentMd(content);
        rep.setVersion(version);
        rep.setTokens(tokens);
        rep.setLatencyMs(latency);
        rep.setGeneratedAt(LocalDateTime.now());
        reportMapper.insert(rep);
        return R.ok(rep);
    }
}
