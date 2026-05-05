package com.rms.instrument.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.customer.entity.Customer;
import com.rms.customer.entity.CustomerSite;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.customer.mapper.CustomerSiteMapper;
import com.rms.instrument.dto.InstrumentListVO;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InstrumentService {

    private final InstrumentMapper mapper;
    private final CustomerMapper customerMapper;
    private final CustomerSiteMapper customerSiteMapper;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String HEX = "0123456789ABCDEF";

    public PageResult<InstrumentListVO> page(String keyword, String brand, String category, Long customerId, Long siteId, int page, int size) {
        LambdaQueryWrapper<Instrument> qw = buildQuery(keyword, brand, category, customerId, siteId);
        Page<Instrument> p = new Page<>(page, size);
        Page<Instrument> result = mapper.selectPage(p, qw);
        List<Instrument> records = result.getRecords();
        if (records.isEmpty()) return PageResult.of(0L, List.of());
        return PageResult.of(result.getTotal(), enrichVO(records));
    }

    public List<InstrumentListVO> listAll(String keyword, String brand, String category, Long customerId, Long siteId) {
        LambdaQueryWrapper<Instrument> qw = buildQuery(keyword, brand, category, customerId, siteId);
        List<Instrument> records = mapper.selectList(qw);
        if (records.isEmpty()) return List.of();
        return enrichVO(records);
    }

    private LambdaQueryWrapper<Instrument> buildQuery(String keyword, String brand, String category, Long customerId, Long siteId) {
        LambdaQueryWrapper<Instrument> qw = new LambdaQueryWrapper<>();
        qw.eq(Instrument::getStatus, 1);
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(Instrument::getSerialNo, keyword)
                    .or().like(Instrument::getModel, keyword)
                    .or().like(Instrument::getAssetNo, keyword));
        }
        if (StringUtils.hasText(brand)) qw.eq(Instrument::getBrand, brand);
        if (StringUtils.hasText(category)) qw.eq(Instrument::getCategory, category);
        if (customerId != null) qw.eq(Instrument::getCustomerId, customerId);
        if (siteId != null) qw.eq(Instrument::getSiteId, siteId);
        qw.orderByDesc(Instrument::getId);
        return qw;
    }

    private List<InstrumentListVO> enrichVO(List<Instrument> records) {
        Set<Long> customerIds = records.stream().map(Instrument::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> siteIds = records.stream().map(Instrument::getSiteId)
                .filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, Customer> customerById = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                    .collect(Collectors.toMap(Customer::getId, c -> c));
        Map<Long, CustomerSite> siteById = siteIds.isEmpty() ? Map.of()
                : customerSiteMapper.selectBatchIds(siteIds).stream()
                    .collect(Collectors.toMap(CustomerSite::getId, s -> s));

        return records.stream().map(i -> {
            InstrumentListVO vo = new InstrumentListVO();
            BeanUtils.copyProperties(i, vo);
            Customer c = customerById.get(i.getCustomerId());
            if (c != null) {
                vo.setCustomerName(c.getName());
                vo.setCustomerShortName(c.getShortName());
            }
            CustomerSite s = siteById.get(i.getSiteId());
            if (s != null) vo.setSiteName(s.getName());
            return vo;
        }).toList();
    }

    public Instrument getById(Long id) {
        Instrument i = mapper.selectById(id);
        if (i == null || !Objects.equals(i.getStatus(), 1)) throw BizException.of(404, "仪器不存在");
        return i;
    }

    public Instrument getByQrCode(String qrCode) {
        LambdaQueryWrapper<Instrument> qw = new LambdaQueryWrapper<>();
        qw.eq(Instrument::getQrCode, qrCode)
                .eq(Instrument::getStatus, 1);
        Instrument i = mapper.selectOne(qw);
        if (i == null) throw BizException.of(404, "二维码无效");
        return i;
    }

    @Transactional
    public Long create(Instrument instrument) {
        if (!StringUtils.hasText(instrument.getBrand()) || !StringUtils.hasText(instrument.getModel())) {
            throw BizException.of(400, "品牌和型号不能为空");
        }
        if (instrument.getCustomerId() == null) {
            throw BizException.of(400, "客户不能为空");
        }
        instrument.setQrCode(generateQrCode());
        instrument.setHealthScore(100);
        instrument.setStatus(1);
        instrument.setTotalRepairs(0);
        instrument.setTotalInspections(0);
        instrument.setTotalPms(0);
        instrument.setQrPrinted(0);
        mapper.insert(instrument);
        return instrument.getId();
    }

    @Transactional
    public void update(Long id, Instrument patch) {
        Instrument exists = getById(id);
        patch.setId(id);
        patch.setQrCode(exists.getQrCode()); // 二维码不可修改
        patch.setCreatedAt(exists.getCreatedAt());
        mapper.updateById(patch);
    }

    @Transactional
    public void delete(Long id) {
        getById(id);
        Instrument patch = new Instrument();
        patch.setId(id);
        patch.setStatus(0);
        mapper.updateById(patch);
    }

    @Transactional
    public void markQrPrinted(Long id) {
        Instrument exists = getById(id);
        exists.setQrPrinted(1);
        exists.setQrPrintedAt(java.time.LocalDateTime.now());
        mapper.updateById(exists);
    }

    @Transactional
    public int markQrPrintedBatch(java.util.List<Long> ids) {
        if (ids == null || ids.isEmpty()) return 0;
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        int count = 0;
        for (Long id : ids) {
            Instrument exists = mapper.selectById(id);
            if (exists == null) continue;
            exists.setQrPrinted(1);
            exists.setQrPrintedAt(now);
            mapper.updateById(exists);
            count++;
        }
        return count;
    }

    private String generateQrCode() {
        StringBuilder sb = new StringBuilder("RMS-");
        for (int i = 0; i < 8; i++) {
            sb.append(HEX.charAt(RANDOM.nextInt(16)));
        }
        return sb.toString();
    }
}
