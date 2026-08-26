package com.starry.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.common.dto.PageResult;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.common.util.PageHelper;
import com.starry.demo.dto.DemoItemCreateReq;
import com.starry.demo.dto.DemoItemRespDTO;
import com.starry.demo.dto.DemoItemUpdateReq;
import com.starry.demo.entity.DemoItem;
import com.starry.demo.mapper.DemoItemMapper;
import com.starry.demo.service.DemoItemService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * DemoItem 业务逻辑实现。
 */
@Service
public class DemoItemServiceImpl implements DemoItemService {

    @Autowired
    DemoItemMapper demoItemMapper;

    @Override
    public PageResult<DemoItemRespDTO> listPage(Integer page, Integer pageSize) {
        Page<DemoItem> pageObj = PageHelper.toPage(page, pageSize);
        LambdaQueryWrapper<DemoItem> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByDesc(DemoItem::getCreatedAt);
        Page<DemoItem> result = demoItemMapper.selectPage(pageObj, wrapper);
        return new PageResult<>(
                result.getRecords().stream().map(DemoItemRespDTO::fromEntity).toList(),
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    @Override
    public DemoItemRespDTO getById(Long id) {
        DemoItem entity = demoItemMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "数据不存在");
        }
        return DemoItemRespDTO.fromEntity(entity);
    }

    @Override
    public DemoItemRespDTO create(DemoItemCreateReq req) {
        DemoItem entity = new DemoItem();
        entity.setName(req.getName());
        entity.setStatus(req.getStatus());
        demoItemMapper.insert(entity);
        return DemoItemRespDTO.fromEntity(entity);
    }

    @Override
    public DemoItemRespDTO update(DemoItemUpdateReq req) {
        DemoItem entity = demoItemMapper.selectById(req.getId());
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "数据不存在");
        }
        if (req.getName() != null) {
            entity.setName(req.getName());
        }
        if (req.getStatus() != null) {
            entity.setStatus(req.getStatus());
        }
        demoItemMapper.updateById(entity);
        return DemoItemRespDTO.fromEntity(entity);
    }

    @Override
    public void delete(Long id) {
        if (demoItemMapper.selectById(id) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "数据不存在");
        }
        demoItemMapper.deleteById(id);
    }
}