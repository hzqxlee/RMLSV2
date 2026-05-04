package com.rms.instrument.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rms.instrument.entity.Instrument;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface InstrumentMapper extends BaseMapper<Instrument> {

    @Select("SELECT COUNT(*) FROM instrument WHERE customer_id = #{customerId} AND status = 1")
    int countByCustomer(@Param("customerId") Long customerId);

    /**
     * 列出该客户的仪器，同时一次查出判定合同状态所需的全部上下文：
     *  - amc_*：当前 ACTIVE + 在有效期内的包年维保合同
     *  - last_*：最近一单 VERIFIED/CLOSED 任务 + 其挂的合同（用于判"维修质保中"）
     *  - pending_*：DRAFT / PENDING_APPROVAL，或 ACTIVE 但起始日在未来的合同（待生效）
     * 由前端按 AMC → 维修质保 → 合同待生效 → 无合同 的优先级取一个展示。
     */
    @Select("""
            SELECT i.*,
                   amc.id           AS amc_contract_id,
                   amc.contract_no  AS amc_contract_no,
                   amc.end_date     AS amc_end_date,
                   last_task.contract_id     AS last_contract_id,
                   last_task.finished_at     AS last_finished_at,
                   last_contract.contract_no AS last_contract_no,
                   last_contract.warranty_months AS last_warranty_months,
                   pending.id           AS pending_contract_id,
                   pending.contract_no  AS pending_contract_no,
                   pending.contract_type AS pending_contract_type,
                   pending.status       AS pending_contract_status,
                   pending.start_date   AS pending_start_date
            FROM instrument i
            LEFT JOIN contract amc ON amc.id = (
                SELECT c.id FROM contract_instrument ci
                JOIN contract c ON c.id = ci.contract_id
                WHERE ci.instrument_id = i.id
                  AND c.contract_type = 'AMC' AND c.status = 'ACTIVE'
                  AND c.start_date <= CURRENT_DATE AND c.end_date >= CURRENT_DATE
                ORDER BY c.end_date DESC LIMIT 1
            )
            LEFT JOIN service_task last_task ON last_task.id = (
                SELECT st.id FROM service_task st
                WHERE st.instrument_id = i.id
                  AND st.status IN ('VERIFIED', 'CLOSED')
                  AND st.finished_at IS NOT NULL
                ORDER BY st.finished_at DESC LIMIT 1
            )
            LEFT JOIN contract last_contract ON last_contract.id = last_task.contract_id
            LEFT JOIN contract pending ON pending.id = (
                SELECT c.id FROM contract_instrument ci
                JOIN contract c ON c.id = ci.contract_id
                WHERE ci.instrument_id = i.id
                  AND (c.status IN ('DRAFT', 'PENDING_APPROVAL')
                       OR (c.status = 'ACTIVE' AND c.start_date > CURRENT_DATE))
                ORDER BY c.id DESC LIMIT 1
            )
            WHERE i.customer_id = #{customerId} AND i.status = 1
            ORDER BY i.id DESC
            """)
    List<Map<String, Object>> listByCustomerWithCoverage(@Param("customerId") Long customerId);

    /**
     * 该客户下被"ACTIVE + 在有效期内的 AMC 合同"覆盖的去重仪器数。
     * 是 "在保仪器数" 的权威口径（不看 instrument.warranty_status 那个没人回写的冗余字段）。
     */
    @Select("""
            SELECT COUNT(DISTINCT ci.instrument_id)
            FROM contract_instrument ci
            JOIN contract c ON c.id = ci.contract_id
            JOIN instrument i ON i.id = ci.instrument_id
            WHERE i.customer_id = #{customerId}
              AND i.status = 1
              AND c.contract_type = 'AMC'
              AND c.status = 'ACTIVE'
              AND c.start_date <= CURRENT_DATE
              AND c.end_date >= CURRENT_DATE
            """)
    int countInWarrantyByCustomer(@Param("customerId") Long customerId);

    /** 全局：被 ACTIVE + 在有效期的 AMC 覆盖的去重仪器数。用于数据看板 KPI。 */
    @Select("""
            SELECT COUNT(DISTINCT ci.instrument_id)
            FROM contract_instrument ci
            JOIN contract c ON c.id = ci.contract_id
            WHERE c.contract_type = 'AMC'
              AND c.status = 'ACTIVE'
              AND c.start_date <= CURRENT_DATE
              AND c.end_date >= CURRENT_DATE
            """)
    int countInWarrantyGlobal();

    /**
     * 该客户下"处在维修质保期"的仪器数（CoverageService 的第 2 类覆盖）：
     * 最近一单 VERIFIED/CLOSED 任务完工至今 ≤ 合同 warranty_months（没挂合同默认 6 个月）。
     * 已被 AMC 覆盖的仪器不重复计入（保持与 CoverageService 的 AMC > 质保 优先级一致）。
     * 月份按 30 天近似，不用 INTERVAL 表达式，H2/MySQL 双端兼容。
     */
    @Select("""
            SELECT COUNT(DISTINCT i.id)
            FROM instrument i
            JOIN service_task st ON st.instrument_id = i.id
            LEFT JOIN contract c ON c.id = st.contract_id
            WHERE i.customer_id = #{customerId}
              AND i.status = 1
              AND st.status IN ('VERIFIED', 'CLOSED')
              AND st.finished_at IS NOT NULL
              AND st.finished_at = (
                  SELECT MAX(st2.finished_at) FROM service_task st2
                  WHERE st2.instrument_id = i.id
                    AND st2.status IN ('VERIFIED', 'CLOSED')
                    AND st2.finished_at IS NOT NULL
              )
              AND TIMESTAMPADD(MONTH, COALESCE(c.warranty_months, 6), CAST(st.finished_at AS DATE))
                  >= CURRENT_DATE
              AND i.id NOT IN (
                  SELECT ci.instrument_id FROM contract_instrument ci
                  JOIN contract c2 ON c2.id = ci.contract_id
                  WHERE c2.contract_type = 'AMC'
                    AND c2.status = 'ACTIVE'
                    AND c2.start_date <= CURRENT_DATE
                    AND c2.end_date >= CURRENT_DATE
              )
            """)
    int countRepairWarrantyByCustomer(@Param("customerId") Long customerId);

    /** 全局版：处在维修质保期（不含已被 AMC 覆盖）的去重仪器数。 */
    @Select("""
            SELECT COUNT(DISTINCT i.id)
            FROM instrument i
            JOIN service_task st ON st.instrument_id = i.id
            LEFT JOIN contract c ON c.id = st.contract_id
            WHERE i.status = 1
              AND st.status IN ('VERIFIED', 'CLOSED')
              AND st.finished_at IS NOT NULL
              AND st.finished_at = (
                  SELECT MAX(st2.finished_at) FROM service_task st2
                  WHERE st2.instrument_id = i.id
                    AND st2.status IN ('VERIFIED', 'CLOSED')
                    AND st2.finished_at IS NOT NULL
              )
              AND TIMESTAMPADD(MONTH, COALESCE(c.warranty_months, 6), CAST(st.finished_at AS DATE))
                  >= CURRENT_DATE
              AND i.id NOT IN (
                  SELECT ci.instrument_id FROM contract_instrument ci
                  JOIN contract c2 ON c2.id = ci.contract_id
                  WHERE c2.contract_type = 'AMC'
                    AND c2.status = 'ACTIVE'
                    AND c2.start_date <= CURRENT_DATE
                    AND c2.end_date >= CURRENT_DATE
              )
            """)
    int countRepairWarrantyGlobal();
}
