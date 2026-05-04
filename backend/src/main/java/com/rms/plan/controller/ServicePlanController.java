package com.rms.plan.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import com.rms.contract.entity.Contract;
import com.rms.contract.mapper.ContractMapper;
import com.rms.customer.entity.Customer;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.plan.entity.ServicePlan;
import com.rms.plan.mapper.ServicePlanMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/service-plans")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class ServicePlanController {

    private final ServicePlanMapper mapper;
    private final CustomerMapper customerMapper;
    private final ContractMapper contractMapper;
    private final InstrumentMapper instrumentMapper;
    private final EngineerMapper engineerMapper;

    @Data
    public static class PlanVO {
        private Long id;
        private Long contractId;
        private String contractNo;
        private Long customerId;
        private String customerName;
        private Long instrumentId;
        private String instrumentLabel;
        private String planType;
        private LocalDate plannedDate;
        private String status;
        private Long scheduledEngineerId;
        private String scheduledEngineerName;
    }

    @GetMapping
    public R<List<PlanVO>> list(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String status) {
        LambdaQueryWrapper<ServicePlan> qw = new LambdaQueryWrapper<>();
        if (from != null) qw.ge(ServicePlan::getPlannedDate, from);
        if (to != null) qw.le(ServicePlan::getPlannedDate, to);
        if (status != null && !status.isBlank()) qw.eq(ServicePlan::getStatus, status);
        qw.orderByAsc(ServicePlan::getPlannedDate);
        return R.ok(mapper.selectList(qw).stream().map(this::toVO).toList());
    }

    private PlanVO toVO(ServicePlan p) {
        PlanVO v = new PlanVO();
        v.setId(p.getId());
        v.setContractId(p.getContractId());
        v.setInstrumentId(p.getInstrumentId());
        v.setPlanType(p.getPlanType());
        v.setPlannedDate(p.getPlannedDate());
        v.setStatus(p.getStatus());
        v.setScheduledEngineerId(p.getScheduledEngineerId());

        if (p.getContractId() != null) {
            Contract c = contractMapper.selectById(p.getContractId());
            if (c != null) {
                v.setContractNo(c.getContractNo());
                v.setCustomerId(c.getCustomerId());
                Customer cust = customerMapper.selectById(c.getCustomerId());
                if (cust != null) v.setCustomerName(cust.getShortName() != null ? cust.getShortName() : cust.getName());
            }
        }
        if (p.getInstrumentId() != null) {
            Instrument i = instrumentMapper.selectById(p.getInstrumentId());
            if (i != null) v.setInstrumentLabel(i.getBrand() + " " + i.getModel());
        }
        if (p.getScheduledEngineerId() != null) {
            Engineer e = engineerMapper.selectById(p.getScheduledEngineerId());
            if (e != null) v.setScheduledEngineerName(e.getRealName());
        }
        return v;
    }
}
