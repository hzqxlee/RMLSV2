package com.rms.customer.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.customer.dto.CustomerListItemVO;
import com.rms.customer.entity.Customer;
import com.rms.contract.mapper.ContractMapper;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.external.EnterpriseCacheStore;
import com.rms.instrument.mapper.InstrumentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerMapper customerMapper;
    private final InstrumentMapper instrumentMapper;
    private final ContractMapper contractMapper;
    private final EnterpriseCacheStore enterpriseCacheStore;

    public PageResult<CustomerListItemVO> page(String keyword, String region, String industry, int page, int size) {
        LambdaQueryWrapper<Customer> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            qw.like(Customer::getName, keyword).or().like(Customer::getCreditCode, keyword);
        }
        if (StringUtils.hasText(region)) qw.eq(Customer::getRegion, region);
        if (StringUtils.hasText(industry)) qw.eq(Customer::getIndustry, industry);
        qw.orderByDesc(Customer::getId);

        Page<Customer> p = new Page<>(page, size);
        Page<Customer> result = customerMapper.selectPage(p, qw);

        List<CustomerListItemVO> list = result.getRecords().stream().map(c -> {
            CustomerListItemVO vo = new CustomerListItemVO();
            vo.setId(c.getId());
            vo.setName(c.getName());
            vo.setShortName(c.getShortName());
            vo.setRegion(c.getRegion());
            vo.setRegionName(c.getRegionName());
            vo.setIndustry(c.getIndustry());
            int total = instrumentMapper.countByCustomer(c.getId());
            int amcCovered = instrumentMapper.countInWarrantyByCustomer(c.getId());
            int repairWarranty = instrumentMapper.countRepairWarrantyByCustomer(c.getId());
            vo.setInstrumentCount(total);
            vo.setInWarrantyCount(amcCovered);
            vo.setRepairWarrantyCount(repairWarranty);
            vo.setOverdueCount(Math.max(0, total - amcCovered - repairWarranty));
            vo.setActiveContractCount(contractMapper.countActiveByCustomer(c.getId()));
            return vo;
        }).toList();

        return PageResult.of(result.getTotal(), list);
    }

    public Customer getById(Long id) {
        Customer c = customerMapper.selectById(id);
        if (c == null) throw BizException.of(404, "客户不存在");
        return c;
    }

    @Transactional
    public Long create(Customer customer) {
        if (!StringUtils.hasText(customer.getName())) {
            throw BizException.of(400, "客户名称不能为空");
        }
        customer.setStatus(1);
        customerMapper.insert(customer);
        try {
            enterpriseCacheStore.upsertFromCustomer(customer);
        } catch (Exception e) {
            // 缓存回写失败不影响客户保存
        }
        return customer.getId();
    }

    @Transactional
    public void update(Long id, Customer customer) {
        Customer exists = getById(id);
        customer.setId(id);
        customer.setCreatedAt(exists.getCreatedAt());
        customerMapper.updateById(customer);
    }

    @Transactional
    public void archive(Long id) {
        Customer exists = getById(id);
        exists.setStatus(0);
        customerMapper.updateById(exists);
    }
}
