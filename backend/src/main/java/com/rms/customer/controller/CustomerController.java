package com.rms.customer.controller;

import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.customer.dto.CustomerListItemVO;
import com.rms.contract.entity.Contract;
import com.rms.contract.mapper.ContractMapper;
import com.rms.customer.entity.Customer;
import com.rms.customer.entity.CustomerContact;
import com.rms.customer.entity.CustomerSite;
import com.rms.customer.mapper.CustomerContactMapper;
import com.rms.customer.mapper.CustomerSiteMapper;
import com.rms.customer.service.CustomerService;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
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
    private final CustomerContactMapper customerContactMapper;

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

    @GetMapping("/{id}/contacts")
    public R<List<CustomerContact>> contacts(@PathVariable Long id) {
        LambdaQueryWrapper<CustomerContact> qw = new LambdaQueryWrapper<>();
        qw.eq(CustomerContact::getCustomerId, id)
                .eq(CustomerContact::getStatus, 1)
                .orderByDesc(CustomerContact::getIsPrimary)
                .orderByAsc(CustomerContact::getId);
        return R.ok(customerContactMapper.selectList(qw));
    }

    @PostMapping("/{id}/contacts")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> createContact(@PathVariable Long id, @RequestBody CustomerContact body) {
        if (body.getName() == null || body.getName().isBlank()) throw BizException.of(400, "联系人姓名不能为空");
        if (body.getPhone() == null || body.getPhone().isBlank()) throw BizException.of(400, "联系人电话不能为空");
        ensureUniquePhone(id, body.getPhone(), null);
        body.setId(null);
        body.setCustomerId(id);
        body.setName(body.getName().trim());
        body.setPhone(body.getPhone().trim());
        body.setIsPrimary(flag(body.getIsPrimary()));
        body.setCanApprove(flag(body.getCanApprove()));
        body.setStatus(1);
        body.setCreatedAt(LocalDateTime.now());
        if (body.getIsPrimary() == 1) clearPrimary(id, null);
        customerContactMapper.insert(body);
        return R.ok(body.getId());
    }

    @PutMapping("/{id}/contacts/{contactId}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> updateContact(
            @PathVariable Long id,
            @PathVariable Long contactId,
            @RequestBody CustomerContact patch) {
        CustomerContact old = requireContact(id, contactId);
        if (patch.getName() != null) {
            if (patch.getName().isBlank()) throw BizException.of(400, "联系人姓名不能为空");
            old.setName(patch.getName().trim());
        }
        if (patch.getPosition() != null) old.setPosition(patch.getPosition());
        if (patch.getPhone() != null) {
            if (patch.getPhone().isBlank()) throw BizException.of(400, "联系人电话不能为空");
            String phone = patch.getPhone().trim();
            ensureUniquePhone(id, phone, contactId);
            old.setPhone(phone);
        }
        if (patch.getPhone2() != null) old.setPhone2(patch.getPhone2());
        if (patch.getEmail() != null) old.setEmail(patch.getEmail());
        if (patch.getWxOpenid() != null) old.setWxOpenid(patch.getWxOpenid());
        if (patch.getCanApprove() != null) old.setCanApprove(flag(patch.getCanApprove()));
        if (patch.getIsPrimary() != null) {
            old.setIsPrimary(flag(patch.getIsPrimary()));
            if (old.getIsPrimary() == 1) clearPrimary(id, contactId);
        }
        customerContactMapper.updateById(old);
        return R.ok();
    }

    @PostMapping("/{id}/contacts/{contactId}/primary")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> setPrimaryContact(@PathVariable Long id, @PathVariable Long contactId) {
        CustomerContact old = requireContact(id, contactId);
        clearPrimary(id, contactId);
        old.setIsPrimary(1);
        customerContactMapper.updateById(old);
        return R.ok();
    }

    @DeleteMapping("/{id}/contacts/{contactId}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> deleteContact(@PathVariable Long id, @PathVariable Long contactId) {
        CustomerContact old = requireContact(id, contactId);
        old.setStatus(0);
        old.setIsPrimary(0);
        customerContactMapper.updateById(old);
        return R.ok();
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

    private CustomerContact requireContact(Long customerId, Long contactId) {
        CustomerContact old = customerContactMapper.selectById(contactId);
        if (old == null || !customerId.equals(old.getCustomerId()) || !Integer.valueOf(1).equals(old.getStatus())) {
            throw BizException.of(404, "联系人不存在");
        }
        return old;
    }

    private void ensureUniquePhone(Long customerId, String phone, Long exceptId) {
        LambdaQueryWrapper<CustomerContact> qw = new LambdaQueryWrapper<>();
        qw.eq(CustomerContact::getCustomerId, customerId)
                .eq(CustomerContact::getPhone, phone)
                .eq(CustomerContact::getStatus, 1);
        if (exceptId != null) qw.ne(CustomerContact::getId, exceptId);
        Long count = customerContactMapper.selectCount(qw);
        if (count != null && count > 0) throw BizException.of(400, "同一客户下联系人电话不能重复");
    }

    private void clearPrimary(Long customerId, Long exceptId) {
        CustomerContact patch = new CustomerContact();
        patch.setIsPrimary(0);
        LambdaQueryWrapper<CustomerContact> qw = new LambdaQueryWrapper<>();
        qw.eq(CustomerContact::getCustomerId, customerId)
                .eq(CustomerContact::getStatus, 1)
                .eq(CustomerContact::getIsPrimary, 1);
        if (exceptId != null) qw.ne(CustomerContact::getId, exceptId);
        customerContactMapper.update(patch, qw);
    }

    private Integer flag(Integer value) {
        return value != null && value == 1 ? 1 : 0;
    }
}
