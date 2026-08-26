package com.starry.common.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 分页数据结构，配合 Result 使用：Result&lt;PageResult&lt;T&gt;&gt;。
 */
@Getter
@Setter
public class PageResult<T> {

    private List<T> list = new ArrayList<>();
    private long total;
    private int page;
    private int pageSize;

    public PageResult() {
    }

    public PageResult(List<T> list, long total, int page, int pageSize) {
        setList(list);
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
    }

    /**
     * 列表为空时返回 []，不返回 null。
     */
    public void setList(List<T> list) {
        this.list = list == null ? new ArrayList<>() : list;
    }

    public static <T> PageResult<T> of(List<T> list, long total, int page, int pageSize) {
        return new PageResult<>(list, total, page, pageSize);
    }

    public static <T> PageResult<T> empty(int page, int pageSize) {
        return new PageResult<>(new ArrayList<>(), 0L, page, pageSize);
    }
}