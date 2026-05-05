package com.rms.customer.controller;

import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.customer.dto.CustomerListItemVO;
import com.rms.contract.entity.Contract;
import com.rms.contract.mapper.ContractMapper;
import com.rms.customer.entity.Customer;
import com.rms.customer.entity.CustomerSite;
import com.rms.customer.mapper.CustomerSiteMapper;
import com.rms.customer.service.CustomerService;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/customers")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class CustomerController {

    private final CustomerService service;
    private final InstrumentMapper instrumentMapper;
    private final ContractMapper contractMapper;
    private final CustomerSiteMapper customerSiteMapper;

    @GetMapping("/{id}/instruments")
    public R<List<java.util.Map<String, Object>>> instruments(@PathVariable Long id) {
        return R.ok(com.rms.common.MapUtils.toCamelKeys(instrumentMapper.listByCustomerWithCoverage(id)));
    }

    @GetMapping("/{id}/contracts")
    public R<List<Contract>> contracts(@PathVariable Long id) {
        LambdaQueryWrapper<Contract> qw = new LambdaQueryWrapper<>();
        qw.eq(Contract::getCustomerId, id).orderByDesc(Contract::getId);
        List<Contract> list = contractMapper.selectList(qw);
        if (com.rms.auth.AuthContext.isEngineerOnly()) {
            for (Contract c : list) {
                c.setAmount(null);
                c.setPaymentTerms(null);
                c.setSignedFileUrl(null);
            }
        }
        return R.ok(list);
    }

    @GetMapping("/{id}/sites")
    public R<List<CustomerSite>> sites(@PathVariable Long id) {
        LambdaQueryWrapper<CustomerSite> qw = new LambdaQueryWrapper<>();
        qw.eq(CustomerSite::getCustomerId, id).orderByAsc(CustomerSite::getId);
        return R.ok(customerSiteMapper.selectList(qw));
    }

    @PostMapping("/{id}/sites")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> createSite(@PathVariable Long id, @RequestBody CustomerSite body) {
        if (body.getName() == null || body.getName().isBlank())
            throw com.rms.common.BizException.of(400, "站点名称不能为空");
        body.setId(null);
        body.setCustomerId(id);
        if (body.getStatus() == null) body.setStatus(1);
        customerSiteMapper.insert(body);
        return R.ok(body.getId());
    }

    @PutMapping("/{id}/sites/{siteId}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> updateSite(@PathVariable Long id, @PathVariable Long siteId, @RequestBody CustomerSite patch) {
        CustomerSite old = customerSiteMapper.selectById(siteId);
        if (old == null || !id.equals(old.getCustomerId()))
            throw com.rms.common.BizException.of(404, "站点不存在");
        if (patch.getName() != null) old.setName(patch.getName());
        if (patch.getCode() != null) old.setCode(patch.getCode());
        if (patch.getAddress() != null) old.setAddress(patch.getAddress());
        if (patch.getFloor() != null) old.setFloor(patch.getFloor());
        if (patch.getAccessNote() != null) old.setAccessNote(patch.getAccessNote());
        if (patch.getContactId() != null) old.setContactId(patch.getContactId());
        customerSiteMapper.updateById(old);
        return R.ok();
    }

    @DeleteMapping("/{id}/sites/{siteId}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> deleteSite(@PathVariable Long id, @PathVariable Long siteId) {
        CustomerSite old = customerSiteMapper.selectById(siteId);
        if (old == null || !id.equals(old.getCustomerId()))
            throw com.rms.common.BizException.of(404, "站点不存在");
        Long refCount = instrumentMapper.selectCount(
                new LambdaQueryWrapper<Instrument>()
                        .eq(Instrument::getSiteId, siteId)
                        .eq(Instrument::getStatus, 1));
        if (refCount != null && refCount > 0)
            throw com.rms.common.BizException.of(400, "仍有 " + refCount + " 台仪器挂在该站点，请先移出或改挂其他站点");
        customerSiteMapper.deleteById(siteId);
        return R.ok();
    }

    @GetMapping
    public R<PageResult<CustomerListItemVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) String industry,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(service.page(keyword, region, industry, page, size));
    }

    @GetMapping("/{id}")
    public R<Customer> detail(@PathVariable Long id) {
        return R.ok(service.getById(id));
    }

    @PostMapping
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> create(@RequestBody Customer customer) {
        return R.ok(service.create(customer));
    }

    @PutMapping("/{id}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> update(@PathVariable Long id, @RequestBody Customer customer) {
        service.update(id, customer);
        return R.ok();
    }

    @PostMapping("/{id}/archive")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> archive(@PathVariable Long id) {
        service.archive(id);
        return R.ok();
    }
}
