package com.rms.contract.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rms.contract.entity.ContractInstrument;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface ContractInstrumentMapper extends BaseMapper<ContractInstrument> {

    /**
     * 列出合同覆盖的仪器 + 服务条款。map-underscore-to-camel-case 已开，
     * 返回字段自动是 camelCase（qrCode / healthScore / inspectionFreq ...）。
     */
    @Select("""
            SELECT ci.id AS coverage_id, ci.contract_id, ci.instrument_id,
                   ci.inspection_freq, ci.pm_freq, ci.parts_policy,
                   ci.parts_limit_amount, ci.remark AS coverage_remark,
                   i.qr_code, i.brand, i.model, i.category, i.serial_no,
                   i.health_score, i.site_id
            FROM contract_instrument ci
            JOIN instrument i ON i.id = ci.instrument_id
            WHERE ci.contract_id = #{contractId}
              AND i.status = 1
            ORDER BY ci.id
            """)
    List<Map<String, Object>> listWithInstrument(@Param("contractId") Long contractId);
}
