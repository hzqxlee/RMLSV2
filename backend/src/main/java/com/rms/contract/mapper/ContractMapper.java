package com.rms.contract.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rms.contract.entity.Contract;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface ContractMapper extends BaseMapper<Contract> {

    @Select("SELECT COUNT(*) FROM contract WHERE customer_id = #{customerId} AND status = 'ACTIVE'")
    int countActiveByCustomer(@Param("customerId") Long customerId);
}
