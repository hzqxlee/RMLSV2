package com.rms.contract.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.R;
import com.rms.contract.entity.ContractTemplate;
import com.rms.contract.mapper.ContractTemplateMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/contract-templates")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF})
public class ContractTemplateController {

    private final ContractTemplateMapper mapper;

    @GetMapping
    public R<List<ContractTemplate>> list(@RequestParam(required = false) String type) {
        LambdaQueryWrapper<ContractTemplate> qw = new LambdaQueryWrapper<>();
        qw.eq(ContractTemplate::getStatus, 1);
        if (StringUtils.hasText(type)) qw.eq(ContractTemplate::getContractType, type);
        qw.orderByAsc(ContractTemplate::getId);
        return R.ok(mapper.selectList(qw));
    }

    @GetMapping("/{id}")
    public R<ContractTemplate> detail(@PathVariable Long id) {
        ContractTemplate t = mapper.selectById(id);
        if (t == null) throw BizException.of(404, "模板不存在");
        return R.ok(t);
    }

    @PostMapping
    @RequireRole({Roles.BOSS})
    public R<Long> create(@RequestBody ContractTemplate t) {
        if (!StringUtils.hasText(t.getName())) throw BizException.of(400, "模板名称不能为空");
        if (!StringUtils.hasText(t.getContractType())) throw BizException.of(400, "合同类型不能为空");
        t.setId(null);
        t.setIsBuiltin(0);
        t.setStatus(1);
        t.setCreatedAt(LocalDateTime.now());
        mapper.insert(t);
        return R.ok(t.getId());
    }

    @PutMapping("/{id}")
    @RequireRole({Roles.BOSS})
    public R<Void> update(@PathVariable Long id, @RequestBody ContractTemplate patch) {
        ContractTemplate exists = mapper.selectById(id);
        if (exists == null) throw BizException.of(404, "模板不存在");
        if (Integer.valueOf(1).equals(exists.getIsBuiltin())) {
            throw BizException.of(400, "内置模板不可修改，请复制后再编辑");
        }
        patch.setId(id);
        patch.setIsBuiltin(exists.getIsBuiltin());
        patch.setCreatedAt(exists.getCreatedAt());
        mapper.updateById(patch);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @RequireRole({Roles.BOSS})
    public R<Void> delete(@PathVariable Long id) {
        ContractTemplate exists = mapper.selectById(id);
        if (exists == null) return R.ok();
        if (Integer.valueOf(1).equals(exists.getIsBuiltin())) {
            throw BizException.of(400, "内置模板不可删除");
        }
        exists.setStatus(0);
        mapper.updateById(exists);
        return R.ok();
    }
}
