package com.rms.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.R;
import com.rms.coverage.CoverageService;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.service.ServiceTaskService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class AiController {

    private final AiGatewayClient ai;
    private final InstrumentMapper instrumentMapper;
    private final ServiceTaskService taskService;
    private final CoverageService coverageService;

    @GetMapping("/health")
    public R<Object> health() {
        try {
            return R.ok(ai.health());
        } catch (Exception e) {
            throw BizException.of(502, "AI 服务不可达: " + e.getMessage());
        }
    }

    /** 仅解析不创建任务，前端可先预览 */
    @PostMapping("/intake/parse")
    public R<Object> parseIntake(@RequestBody Map<String, String> body) {
        String text = body.getOrDefault("text", "");
        if (text.isBlank()) throw BizException.of(400, "text 不能为空");
        try {
            return R.ok(ai.intake(text));
        } catch (Exception e) {
            log.warn("AI intake failed: {}", e.getMessage());
            throw BizException.of(502, "AI 调用失败: " + e.getMessage());
        }
    }

    /** 解析并创建任务（扫码报修主路径） */
    @PostMapping("/intake/create-task")
    public R<Map<String, Object>> createFromIntake(@RequestBody Map<String, Object> body) {
        String text = String.valueOf(body.getOrDefault("text", ""));
        Long customerId = body.get("customerId") == null ? null : Long.valueOf(body.get("customerId").toString());
        Long instrumentId = body.get("instrumentId") == null ? null : Long.valueOf(body.get("instrumentId").toString());
        String source = (String) body.getOrDefault("source", "STAFF");
        if (text.isBlank()) throw BizException.of(400, "text 不能为空");

        // 1. 调 AI 解析
        Map<String, Object> aiResp = ai.intake(text);
        @SuppressWarnings("unchecked")
        Map<String, Object> aiData = (Map<String, Object>) aiResp.getOrDefault("data", Map.of());

        // 2. 定位仪器（必须识别到才允许 AI 报修，否则走合同路径）
        Instrument inst = null;
        if (instrumentId != null) {
            inst = instrumentMapper.selectById(instrumentId);
        } else if (customerId != null && aiData.get("brand") != null && aiData.get("model") != null) {
            LambdaQueryWrapper<Instrument> qw = new LambdaQueryWrapper<>();
            qw.eq(Instrument::getCustomerId, customerId)
              .eq(Instrument::getBrand, aiData.get("brand"))
              .eq(Instrument::getModel, aiData.get("model"))
              .last("LIMIT 1");
            inst = instrumentMapper.selectOne(qw);
        }
        if (inst == null) {
            throw BizException.of(400, "未识别到具体仪器。AI 报修仅支持已建档仪器；请通过「合同管理」新建维修合同后下派任务。");
        }

        // 3. 覆盖判定：AMC 在保 / 质保期内 / 否则拒绝
        CoverageService.CoverageResult cov = coverageService.check(inst.getId());
        if (!cov.isCovered()) {
            throw BizException.of(400, "【" + inst.getBrand() + " " + inst.getModel()
                    + "】" + cov.getDescription());
        }

        // 4. 建任务（免费，带合同 & 覆盖类型标记）
        ServiceTask task = new ServiceTask();
        task.setTaskType("REPAIR");
        task.setSource(source);
        task.setCustomerId(inst.getCustomerId());
        task.setSiteId(inst.getSiteId());
        task.setInstrumentId(inst.getId());
        task.setContractId(cov.getContractId());
        task.setIsFree(1);
        task.setFaultDesc((String) aiData.getOrDefault("faultDesc", text));
        task.setPriority((String) aiData.getOrDefault("priority", "NORMAL"));
        task.setAiIntakeRaw((String) aiData.getOrDefault("rawLlmContent", ""));
        String covRemark = "[" + cov.getType() + "] " + cov.getDescription();
        task.setRemark(task.getRemark() == null ? covRemark : covRemark + "\n" + task.getRemark());
        Long taskId = taskService.create(task);

        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        result.put("aiParsed", aiData);
        result.put("matchedInstrumentId", inst.getId());
        result.put("matchedContractId", cov.getContractId());
        result.put("coverageType", cov.getType());
        result.put("coverageDescription", cov.getDescription());
        result.put("isFree", true);
        return R.ok(result);
    }

    @PostMapping("/diagnose")
    public R<Object> diagnose(@RequestBody Map<String, String> body) {
        String brand = body.getOrDefault("brand", "");
        String model = body.getOrDefault("model", "");
        String symptom = body.getOrDefault("symptom", "");
        if (symptom.isBlank()) throw BizException.of(400, "symptom 不能为空");
        try {
            return R.ok(ai.diagnose(brand, model, symptom));
        } catch (Exception e) {
            throw BizException.of(502, "AI 诊断失败: " + e.getMessage());
        }
    }

    @PostMapping("/report/task")
    public R<Object> reportTask(@RequestBody Map<String, String> body) {
        String taskInfo = body.getOrDefault("taskInfo", "");
        if (taskInfo.isBlank()) throw BizException.of(400, "taskInfo 不能为空");
        try {
            return R.ok(ai.reportTask(taskInfo));
        } catch (Exception e) {
            throw BizException.of(502, "AI 报告生成失败: " + e.getMessage());
        }
    }
}
