package com.wangjin.salon.service.mapper;

import com.wangjin.salon.service.model.vo.*;
import org.apache.ibatis.annotations.*;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface AgendaMapper {
    List<AgendaEntryVO> day(@Param("t") Long tenant, @Param("store") Long store, @Param("day") LocalDate day);
    List<AgendaEntryVO> notices(@Param("t") Long tenant, @Param("store") Long store);
    List<AgendaOptionVO> staff(@Param("t") Long tenant,@Param("store") Long store);
    List<AgendaOptionVO> services(@Param("t") Long tenant);
    AgendaEntryVO entry(@Param("t") Long tenant,@Param("store") Long store,@Param("id") Long id);
    Long lockStaff(@Param("t") Long tenant,@Param("staff") Long staff);
    int conflicts(@Param("t") Long tenant,@Param("r") AgendaEntryVO entry);
    void insert(@Param("t") Long tenant,@Param("store") Long store,@Param("r") AgendaEntryVO entry,@Param("user") Long user);
    int change(@Param("t") Long tenant,@Param("r") AgendaEntryVO entry);
    void notifyChange(@Param("t") Long tenant,@Param("store") Long store,@Param("r") AgendaEntryVO entry,@Param("user") Long user,@Param("id") Long id);
    int contacted(@Param("t") Long tenant,@Param("store") Long store,@Param("id") Long id,@Param("user") Long user);
}
