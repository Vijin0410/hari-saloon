package com.wangjin.salon.service.converter;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.model.form.ReconStatementImportForm;
import com.wangjin.salon.service.model.vo.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import java.util.List;
/** 对账 HTTP 模型转换。 */
@Mapper(componentModel = "spring")
public interface ReconciliationConverter {
    @Mapping(target = "lines", ignore = true)
    ReconStatementVO toVO(SalonReconStatementBatch entity);
    List<ReconStatementVO.Line> toLines(List<SalonReconStatementLine> entities);
    List<ReconAdjustmentVO> toAdjustments(List<SalonReconAdjustment> entities);
    SalonReconStatementBatch toEntity(ReconStatementImportForm form);
    SalonReconStatementLine toEntity(ReconStatementImportForm.Line form);
}
