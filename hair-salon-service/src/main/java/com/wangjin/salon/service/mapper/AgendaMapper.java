package com.wangjin.salon.service.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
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
    List<AgendaEntryVO> month(@Param("t") Long tenant, @Param("store") Long store,
                              @Param("first") LocalDate first, @Param("next") LocalDate next);
    // SQL 明确限定服务端租户，规避解析器将 FOR UPDATE 放到 ORDER BY 前。
    @InterceptorIgnore(tenantLine = "true")
    List<Long> lockTeam(@Param("t") Long tenant, @Param("ids") List<Long> ids);
    List<AgendaEntryVO> occupied(@Param("t") Long tenant, @Param("ids") List<Long> ids,
                                 @Param("first") LocalDate first, @Param("next") LocalDate next);
    int retire(@Param("t") Long tenant, @Param("store") Long store, @Param("ids") List<Long> ids);
    void addRoster(@Param("t") Long tenant, @Param("store") Long store, @Param("user") Long user,
                   @Param("rows") List<AgendaEntryVO> rows);
    Long lockStaff(@Param("t") Long tenant,@Param("staff") Long staff);
    int conflicts(@Param("t") Long tenant,@Param("r") AgendaEntryVO entry);
    void insert(@Param("t") Long tenant,@Param("store") Long store,@Param("r") AgendaEntryVO entry,@Param("user") Long user);
    int change(@Param("t") Long tenant,@Param("r") AgendaEntryVO entry);
    void notifyChange(@Param("t") Long tenant,@Param("store") Long store,@Param("r") AgendaEntryVO entry,@Param("user") Long user,@Param("id") Long id);
    int contacted(@Param("t") Long tenant,@Param("store") Long store,@Param("id") Long id,@Param("user") Long user);
}
