package com.starry.common.util;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.starry.common.dto.PageResult;

/**
 * 分页工具类，负责前端分页参数与 MyBatis-Plus Page 之间的转换。
 */
public final class PageHelper {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private PageHelper() {
    }

    /**
     * 将前端分页参数转换为 MyBatis-Plus 的 Page 对象。
     *
     * @param page     当前页码（从 1 开始）
     * @param pageSize 每页条数（默认 20，最大 100）
     * @return MyBatis-Plus Page 对象
     */
    public static <T> com.baomidou.mybatisplus.extension.plugins.pagination.Page<T> toPage(Integer page, Integer pageSize) {
        int p = page == null || page < 1 ? 1 : page;
        int size = pageSize == null || pageSize < 1 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        return new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(p, size);
    }

    /**
     * 将 MyBatis-Plus 分页查询结果转换为 PageResult。
     *
     * @param page MyBatis-Plus 分页结果
     * @return PageResult
     */
    public static <T> PageResult<T> toPageResult(IPage<T> page) {
        return new PageResult<>(page.getRecords(), page.getTotal(), (int) page.getCurrent(), (int) page.getSize());
    }
}
