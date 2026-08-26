package com.starry.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.demo.entity.DemoItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * DemoItem Mapper。
 */
@Mapper
public interface DemoItemMapper extends BaseMapper<DemoItem> {
}