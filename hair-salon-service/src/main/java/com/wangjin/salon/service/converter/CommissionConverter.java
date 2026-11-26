package com.wangjin.salon.service.converter;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.model.form.CommissionRuleForm;
import com.wangjin.salon.service.model.vo.*;
import org.mapstruct.Mapper;
@Mapper(componentModel = "spring")
public interface CommissionConverter {
    SalonCommissionRule form2Entity(CommissionRuleForm form);
    CommissionRuleVO rule2Vo(SalonCommissionRule entity);
    CommissionRecordVO record2Vo(SalonCommissionRecord entity);
}
