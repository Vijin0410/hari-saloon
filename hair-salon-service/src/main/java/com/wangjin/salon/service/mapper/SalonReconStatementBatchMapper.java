package com.wangjin.salon.service.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wangjin.salon.service.model.entity.SalonReconStatementBatch;
import org.apache.ibatis.annotations.Mapper;
/** 平台账单批次 Mapper；门店范围由领域服务重算。 */
@Mapper
public interface SalonReconStatementBatchMapper extends BaseMapper<SalonReconStatementBatch> {}
