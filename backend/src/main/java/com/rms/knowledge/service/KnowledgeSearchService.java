package com.rms.knowledge.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.knowledge.entity.KnowledgeDoc;
import com.rms.knowledge.mapper.KnowledgeDocMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.service.TaskAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class KnowledgeSearchService {

    private static final Pattern ALNUM_TERM = Pattern.compile("[a-z0-9][a-z0-9._-]*");

    private final KnowledgeDocMapper docMapper;
    private final InstrumentMapper instrumentMapper;
    private final TaskAccessService taskAccessService;

    public List<SearchHit> searchForTask(Long taskId, int limit) {
        ServiceTask task = taskAccessService.requireCanAccess(taskId);
        Instrument instrument = task.getInstrumentId() == null ? null : instrumentMapper.selectById(task.getInstrumentId());
        return search(new SearchInput(
                task.getFaultDesc(),
                instrument == null ? null : instrument.getBrand(),
                instrument == null ? null : instrument.getModel(),
                instrument == null ? null : instrument.getCategory(),
                task.getTaskType(),
                limit));
    }

    public List<SearchHit> search(String keyword, String brand, String model, String category, int limit) {
        return search(new SearchInput(keyword, brand, model, category, null, limit));
    }

    public void markUsed(List<SearchHit> hits) {
        if (hits == null || hits.isEmpty()) return;
        for (SearchHit hit : hits) {
            KnowledgeDoc doc = docMapper.selectById(hit.id());
            if (doc == null) continue;
            doc.setUsageCount((doc.getUsageCount() == null ? 0 : doc.getUsageCount()) + 1);
            docMapper.updateById(doc);
        }
    }

    public String toPromptBlock(List<SearchHit> hits) {
        if (hits == null || hits.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hits.size(); i++) {
            SearchHit hit = hits.get(i);
            sb.append("[").append(i + 1).append("] ")
                    .append(nullToEmpty(hit.docType())).append(" ")
                    .append(hit.title()).append("\n");
            if (StringUtils.hasText(hit.brand()) || StringUtils.hasText(hit.model()) || StringUtils.hasText(hit.faultTags())) {
                sb.append("    品牌型号/标签: ")
                        .append(joinNonBlank(hit.brand(), hit.model(), hit.faultTags()))
                        .append("\n");
            }
            if (StringUtils.hasText(hit.summary())) {
                sb.append("    摘要: ").append(hit.summary()).append("\n");
            }
            if (StringUtils.hasText(hit.excerpt())) {
                sb.append("    摘录: ").append(hit.excerpt()).append("\n");
            }
        }
        return sb.toString();
    }

    public String toMarkdownReferences(List<SearchHit> hits) {
        if (hits == null || hits.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("\n## 参考知识库\n");
        for (int i = 0; i < hits.size(); i++) {
            SearchHit hit = hits.get(i);
            sb.append(i + 1).append(". ")
                    .append(hit.title())
                    .append("（").append(nullToEmpty(hit.docType()));
            if (StringUtils.hasText(hit.brand()) || StringUtils.hasText(hit.model())) {
                sb.append(" · ").append(joinNonBlank(hit.brand(), hit.model()));
            }
            sb.append("，匹配度 ").append(hit.score()).append("）");
            if (StringUtils.hasText(hit.summary())) {
                sb.append("\n   ").append(hit.summary());
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private List<SearchHit> search(SearchInput input) {
        int limit = Math.max(1, Math.min(input.limit(), 10));
        List<KnowledgeDoc> docs = docMapper.selectList(new LambdaQueryWrapper<KnowledgeDoc>()
                .eq(KnowledgeDoc::getStatus, 1)
                .orderByDesc(KnowledgeDoc::getIsFeatured)
                .orderByDesc(KnowledgeDoc::getQualityScore)
                .orderByDesc(KnowledgeDoc::getUsageCount)
                .last("LIMIT 200"));

        List<String> terms = extractTerms(input.keyword(), input.taskType());
        List<SearchHit> hits = docs.stream()
                .map(doc -> score(doc, input, terms))
                .filter(hit -> hit.score() > 0)
                .sorted(Comparator.comparingInt(SearchHit::score).reversed()
                        .thenComparing(SearchHit::qualityScore, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(SearchHit::id, Comparator.reverseOrder()))
                .limit(limit)
                .toList();

        if (!hits.isEmpty()) return hits;

        return docs.stream()
                .map(doc -> new SearchHit(
                        doc.getId(),
                        doc.getDocType(),
                        doc.getTitle(),
                        doc.getBrand(),
                        doc.getModel(),
                        doc.getCategory(),
                        doc.getFaultTags(),
                        doc.getSummary(),
                        doc.getQualityScore(),
                        doc.getIsFeatured(),
                        doc.getUsageCount(),
                        baselineScore(doc),
                        "精选/高质量文档",
                        excerpt(doc)))
                .sorted(Comparator.comparingInt(SearchHit::score).reversed()
                        .thenComparing(SearchHit::id, Comparator.reverseOrder()))
                .limit(limit)
                .toList();
    }

    private SearchHit score(KnowledgeDoc doc, SearchInput input, List<String> terms) {
        int score = baselineScore(doc);
        List<String> reasons = new ArrayList<>();

        if (fieldMatches(doc.getBrand(), input.brand())) {
            score += 35;
            addReason(reasons, "品牌匹配");
        }
        if (fieldMatches(doc.getModel(), input.model())) {
            score += 45;
            addReason(reasons, "型号匹配");
        }
        if (fieldMatches(doc.getCategory(), input.category())) {
            score += 10;
            addReason(reasons, "分类匹配");
        }

        String keyword = lower(input.keyword());
        for (String term : terms) {
            if (containsTerm(doc.getFaultTags(), term) || tagMatchesFault(doc.getFaultTags(), keyword, term)) {
                score += 22;
                addReason(reasons, "故障标签匹配");
            } else if (containsTerm(doc.getTitle(), term)) {
                score += 14;
                addReason(reasons, "标题匹配");
            } else if (containsTerm(doc.getSummary(), term)) {
                score += 8;
                addReason(reasons, "摘要匹配");
            } else if (containsTerm(doc.getContent(), term)) {
                score += 4;
                addReason(reasons, "正文匹配");
            }
        }

        return new SearchHit(
                doc.getId(),
                doc.getDocType(),
                doc.getTitle(),
                doc.getBrand(),
                doc.getModel(),
                doc.getCategory(),
                doc.getFaultTags(),
                doc.getSummary(),
                doc.getQualityScore(),
                doc.getIsFeatured(),
                doc.getUsageCount(),
                score,
                reasons.isEmpty() ? "精选/高质量文档" : String.join("、", reasons),
                excerpt(doc));
    }

    private int baselineScore(KnowledgeDoc doc) {
        int score = 0;
        if (doc.getIsFeatured() != null && doc.getIsFeatured() == 1) score += 8;
        if (doc.getQualityScore() != null) score += Math.max(0, doc.getQualityScore() / 10);
        if (doc.getUsageCount() != null && doc.getUsageCount() > 0) score += Math.min(5, doc.getUsageCount() / 5);
        return score;
    }

    private List<String> extractTerms(String... values) {
        Set<String> terms = new LinkedHashSet<>();
        for (String value : values) {
            if (!StringUtils.hasText(value)) continue;
            String text = lower(value);
            Matcher matcher = ALNUM_TERM.matcher(text);
            while (matcher.find()) {
                String term = matcher.group();
                if (term.length() >= 2) terms.add(term);
            }
            for (String part : text.split("[\\s,，;；、/|:：()（）]+")) {
                String term = part.trim();
                if (term.length() >= 2 && term.length() <= 24) terms.add(term);
            }
        }
        return terms.stream().limit(30).toList();
    }

    private boolean fieldMatches(String docValue, String queryValue) {
        if (!StringUtils.hasText(docValue) || !StringUtils.hasText(queryValue)) return false;
        String doc = lower(docValue);
        String query = lower(queryValue);
        return doc.equals(query) || doc.contains(query) || query.contains(doc);
    }

    private boolean tagMatchesFault(String tags, String fault, String term) {
        if (!StringUtils.hasText(tags)) return false;
        for (String raw : tags.split("[,，;；、/|]+")) {
            String tag = lower(raw);
            if (!StringUtils.hasText(tag)) continue;
            if (StringUtils.hasText(fault) && (fault.contains(tag) || tag.contains(fault))) return true;
            if (tag.contains(term) || term.contains(tag)) return true;
        }
        return false;
    }

    private boolean containsTerm(String value, String term) {
        return StringUtils.hasText(value) && StringUtils.hasText(term) && lower(value).contains(term);
    }

    private String excerpt(KnowledgeDoc doc) {
        String source = StringUtils.hasText(doc.getContent()) ? doc.getContent() : doc.getSummary();
        if (!StringUtils.hasText(source)) return "";
        String normalized = source.replaceAll("\\s+", " ").trim();
        return normalized.length() <= 220 ? normalized : normalized.substring(0, 220) + "...";
    }

    private void addReason(List<String> reasons, String reason) {
        if (!reasons.contains(reason)) reasons.add(reason);
    }

    private String lower(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String joinNonBlank(String... values) {
        List<String> parts = new ArrayList<>();
        for (String value : values) {
            if (StringUtils.hasText(value)) parts.add(value.trim());
        }
        return String.join(" / ", parts);
    }

    private record SearchInput(String keyword, String brand, String model, String category, String taskType, int limit) {}

    public record SearchHit(
            Long id,
            String docType,
            String title,
            String brand,
            String model,
            String category,
            String faultTags,
            String summary,
            Integer qualityScore,
            Integer isFeatured,
            Integer usageCount,
            int score,
            String reason,
            String excerpt) {}
}
