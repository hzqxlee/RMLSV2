package com.rms.knowledge.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.knowledge.entity.KnowledgeDoc;
import com.rms.knowledge.mapper.KnowledgeDocMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/knowledge")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class KnowledgeController {

    private final KnowledgeDocMapper mapper;

    @GetMapping("/docs")
    public R<PageResult<KnowledgeDoc>> list(
            @RequestParam(required = false) String docType,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        LambdaQueryWrapper<KnowledgeDoc> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(docType)) qw.eq(KnowledgeDoc::getDocType, docType);
        if (StringUtils.hasText(brand)) qw.eq(KnowledgeDoc::getBrand, brand);
        if (StringUtils.hasText(keyword)) qw.and(w -> w.like(KnowledgeDoc::getTitle, keyword).or().like(KnowledgeDoc::getFaultTags, keyword));
        qw.eq(KnowledgeDoc::getStatus, 1);
        qw.orderByDesc(KnowledgeDoc::getIsFeatured).orderByDesc(KnowledgeDoc::getQualityScore);
        Page<KnowledgeDoc> p = mapper.selectPage(new Page<>(page, size), qw);
        return R.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @GetMapping("/docs/{id}")
    public R<KnowledgeDoc> detail(@PathVariable Long id) {
        KnowledgeDoc d = mapper.selectById(id);
        if (d == null) throw BizException.of(404, "文档不存在");
        d.setUsageCount((d.getUsageCount() == null ? 0 : d.getUsageCount()) + 1);
        mapper.updateById(d);
        return R.ok(d);
    }

    @PostMapping("/docs")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> create(@RequestBody KnowledgeDoc doc) {
        if (!StringUtils.hasText(doc.getDocType()) || !StringUtils.hasText(doc.getTitle())) {
            throw BizException.of(400, "类型和标题必填");
        }
        if (doc.getQualityScore() == null) doc.setQualityScore(50);
        if (doc.getIsFeatured() == null) doc.setIsFeatured(0);
        if (doc.getStatus() == null) doc.setStatus(1);
        if (doc.getUsageCount() == null) doc.setUsageCount(0);
        mapper.insert(doc);
        return R.ok(doc.getId());
    }

    @PostMapping("/docs/{id}/feature")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> feature(@PathVariable Long id) {
        KnowledgeDoc d = mapper.selectById(id);
        if (d == null) throw BizException.of(404, "文档不存在");
        d.setIsFeatured(d.getIsFeatured() == 1 ? 0 : 1);
        mapper.updateById(d);
        return R.ok();
    }
}
