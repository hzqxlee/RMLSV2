package com.rms.coverage;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.contract.entity.Contract;
import com.rms.contract.entity.ContractInstrument;
import com.rms.contract.mapper.ContractInstrumentMapper;
import com.rms.contract.mapper.ContractMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * 仪器维修覆盖判定：
 * 1) AMC：存在 ACTIVE 且在有效期内的 AMC 合同，且 contract_instrument 里包含该仪器 → 免费维修
 * 2) 质保：该仪器上一次 VERIFIED/CLOSED 任务完工在 180 天内 → 质保期内免费
 * 3) 以上都不满足 → 不覆盖，AI 报修应拒绝，应走合同流程
 */
@Service
@RequiredArgsConstructor
public class CoverageService {

    /** 合同未指定质保期时的兜底（月）。 */
    public static final int DEFAULT_WARRANTY_MONTHS = 6;

    private final ContractInstrumentMapper ciMapper;
    private final ContractMapper contractMapper;
    private final ServiceTaskMapper taskMapper;

    public enum CoverageType { AMC, WARRANTY, NONE }

    @Data
    public static class CoverageResult {
        private boolean covered;
        private CoverageType type;
        private Long contractId;
        private String description;

        public static CoverageResult of(CoverageType type, Long contractId, String desc, boolean covered) {
            CoverageResult r = new CoverageResult();
            r.covered = covered; r.type = type; r.contractId = contractId; r.description = desc;
            return r;
        }
    }

    public CoverageResult check(Long instrumentId) {
        if (instrumentId == null) {
            return CoverageResult.of(CoverageType.NONE, null, "未识别到仪器", false);
        }

        // 1) AMC 覆盖：查 contract_instrument，然后筛 ACTIVE + 在有效期 + 类型 AMC
        List<ContractInstrument> cis = ciMapper.selectList(
                new LambdaQueryWrapper<ContractInstrument>().eq(ContractInstrument::getInstrumentId, instrumentId));
        LocalDate today = LocalDate.now();
        for (ContractInstrument ci : cis) {
            Contract c = contractMapper.selectById(ci.getContractId());
            if (c == null) continue;
            if (!"ACTIVE".equals(c.getStatus())) continue;
            if (!"AMC".equals(c.getContractType())) continue;
            if (c.getStartDate() == null || c.getEndDate() == null) continue;
            if (c.getStartDate().isAfter(today) || c.getEndDate().isBefore(today)) continue;
            return CoverageResult.of(CoverageType.AMC, c.getId(),
                    "包年维保合同 " + c.getContractNo() + " 覆盖至 " + c.getEndDate(), true);
        }

        // 2) 质保期：从该仪器所有 VERIFIED/CLOSED 任务里挑最近一单，按其合同的质保月数判定
        LambdaQueryWrapper<ServiceTask> qw = new LambdaQueryWrapper<>();
        qw.eq(ServiceTask::getInstrumentId, instrumentId)
          .in(ServiceTask::getStatus, "VERIFIED", "CLOSED")
          .isNotNull(ServiceTask::getFinishedAt)
          .orderByDesc(ServiceTask::getFinishedAt)
          .last("LIMIT 1");
        ServiceTask last = taskMapper.selectOne(qw);
        if (last != null && last.getFinishedAt() != null) {
            int months = DEFAULT_WARRANTY_MONTHS;
            if (last.getContractId() != null) {
                Contract lc = contractMapper.selectById(last.getContractId());
                if (lc != null && lc.getWarrantyMonths() != null) months = lc.getWarrantyMonths();
            }
            LocalDate warrantyEnd = last.getFinishedAt().plusMonths(months).toLocalDate();
            if (!warrantyEnd.isBefore(today)) {
                return CoverageResult.of(CoverageType.WARRANTY, last.getContractId(),
                        "上次维修 " + last.getTaskNo() + " 完工于 " + last.getFinishedAt().toLocalDate()
                                + "，" + months + " 个月质保期至 " + warrantyEnd, true);
            }
        }

        // 3) 不覆盖
        return CoverageResult.of(CoverageType.NONE, null,
                "该仪器不在维保合同内，也不在上次维修后的半年质保期内；请通过合同管理新建维修合同", false);
    }
}
