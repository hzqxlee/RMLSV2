package com.rms.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rms.task.entity.ServiceTask;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface ServiceTaskMapper extends BaseMapper<ServiceTask> {

    /** 个人待办：主工程师或协作者 + 未完结（未 VERIFIED/CLOSED/CANCELLED）。带客户/仪器信息。SLA 紧的排前面。 */
    @Select("""
            SELECT t.*,
                   cus.name       AS customer_name,
                   cus.short_name AS customer_short_name,
                   i.brand, i.model, i.serial_no, i.qr_code
            FROM service_task t
            LEFT JOIN customer cus ON cus.id = t.customer_id
            LEFT JOIN instrument i ON i.id = t.instrument_id
            WHERE (t.primary_engineer_id = #{engineerId}
                   OR EXISTS (SELECT 1 FROM task_engineer te
                              WHERE te.task_id = t.id AND te.engineer_id = #{engineerId}))
              AND t.status IN ('NEW', 'DISPATCHED', 'ONSITE', 'DIAGNOSED', 'REPAIRING')
            ORDER BY
              CASE WHEN t.sla_arrive_deadline IS NULL THEN 1 ELSE 0 END,
              t.sla_arrive_deadline ASC,
              t.id DESC
            LIMIT 50
            """)
    List<Map<String, Object>> listMyOpen(@Param("engineerId") Long engineerId);

    /** 个人完成：最近 20 条 VERIFIED/CLOSED。 */
    @Select("""
            SELECT t.*,
                   cus.name       AS customer_name,
                   cus.short_name AS customer_short_name,
                   i.brand, i.model, i.serial_no, i.qr_code
            FROM service_task t
            LEFT JOIN customer cus ON cus.id = t.customer_id
            LEFT JOIN instrument i ON i.id = t.instrument_id
            WHERE (t.primary_engineer_id = #{engineerId}
                   OR EXISTS (SELECT 1 FROM task_engineer te
                              WHERE te.task_id = t.id AND te.engineer_id = #{engineerId}))
              AND t.status IN ('VERIFIED', 'CLOSED')
              AND t.finished_at IS NOT NULL
            ORDER BY t.finished_at DESC
            LIMIT 20
            """)
    List<Map<String, Object>> listMyRecentDone(@Param("engineerId") Long engineerId);

    /** 个人 KPI：待办 / 本月完成 / 本年完成 / 平均处理时长（小时）。 */
    @Select("""
            SELECT
              SUM(CASE WHEN t.status IN ('NEW','DISPATCHED','ONSITE','DIAGNOSED','REPAIRING') THEN 1 ELSE 0 END) AS open_count,
              SUM(CASE WHEN t.status IN ('VERIFIED','CLOSED') AND t.finished_at IS NOT NULL
                        AND YEAR(t.finished_at) = YEAR(CURRENT_DATE)
                        AND MONTH(t.finished_at) = MONTH(CURRENT_DATE)
                      THEN 1 ELSE 0 END) AS done_month,
              SUM(CASE WHEN t.status IN ('VERIFIED','CLOSED') AND t.finished_at IS NOT NULL
                        AND YEAR(t.finished_at) = YEAR(CURRENT_DATE)
                      THEN 1 ELSE 0 END) AS done_year,
              AVG(CASE WHEN t.status IN ('VERIFIED','CLOSED') AND t.finished_at IS NOT NULL
                       THEN TIMESTAMPDIFF(HOUR, t.created_at, t.finished_at) END) AS avg_hours
            FROM service_task t
            WHERE (t.primary_engineer_id = #{engineerId}
                   OR EXISTS (SELECT 1 FROM task_engineer te
                              WHERE te.task_id = t.id AND te.engineer_id = #{engineerId}))
            """)
    Map<String, Object> myKpi(@Param("engineerId") Long engineerId);
}
