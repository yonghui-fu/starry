package com.starry.demo.service;

import com.starry.common.dto.PageResult;
import com.starry.demo.dto.DemoItemCreateReq;
import com.starry.demo.dto.DemoItemRespDTO;
import com.starry.demo.dto.DemoItemUpdateReq;

/**
 * DemoItem 业务逻辑接口。
 */
public interface DemoItemService {

    /**
     * 分页查询
     */
    PageResult<DemoItemRespDTO> listPage(Integer page, Integer pageSize);

    /**
     * 根据ID查询
     */
    DemoItemRespDTO getById(Long id);

    /**
     * 创建
     */
    DemoItemRespDTO create(DemoItemCreateReq req);

    /**
     * 更新
     */
    DemoItemRespDTO update(DemoItemUpdateReq req);

    /**
     * 删除
     */
    void delete(Long id);
}