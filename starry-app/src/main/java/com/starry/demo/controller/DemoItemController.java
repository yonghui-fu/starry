package com.starry.demo.controller;

import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.demo.dto.DemoItemCreateReq;
import com.starry.demo.dto.DemoItemRespDTO;
import com.starry.demo.dto.DemoItemUpdateReq;
import com.starry.demo.service.DemoItemService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * DemoItem CRUD 接口。
 */
@RestController
@RequestMapping("/api/v1/demo-items")
public class DemoItemController {

    @Autowired
    DemoItemService demoItemService;

    /**
     * 分页列表
     */
    @GetMapping
    public Result<PageResult<DemoItemRespDTO>> listPage(
            @RequestParam(required = false, defaultValue = "1") Integer page,
            @RequestParam(required = false, defaultValue = "20") Integer pageSize) {
        return Result.ok(demoItemService.listPage(page, pageSize));
    }

    /**
     * 详情
     */
    @GetMapping("/{id}")
    public Result<DemoItemRespDTO> getById(@PathVariable Long id) {
        return Result.ok(demoItemService.getById(id));
    }

    /**
     * 创建
     */
    @PostMapping
    public Result<DemoItemRespDTO> create(@Valid @RequestBody DemoItemCreateReq req) {
        return Result.ok(demoItemService.create(req));
    }

    /**
     * 更新
     */
    @PutMapping("/{id}")
    public Result<DemoItemRespDTO> update(@PathVariable Long id, @Valid @RequestBody DemoItemUpdateReq req) {
        req.setId(id);
        return Result.ok(demoItemService.update(req));
    }

    /**
     * 删除
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        demoItemService.delete(id);
        return Result.ok();
    }
}