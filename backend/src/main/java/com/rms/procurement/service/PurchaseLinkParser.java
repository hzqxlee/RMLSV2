package com.rms.procurement.service;

import lombok.Data;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PurchaseLinkParser {

    private static final List<String> TITLE_KEYS = List.of(
            "title", "name", "keyword", "q", "skuName", "spuName",
            "goodsName", "goods_name", "itemTitle", "item_title", "desc", "description");
    private static final List<String> PRICE_KEYS = List.of(
            "price", "salePrice", "skuPrice", "actual_price", "amount");
    private static final List<String> ID_KEYS = List.of(
            "id", "itemId", "item_id", "skuId", "sku_id", "goodsId", "goods_id", "productId");
    private static final List<String> SELLER_KEYS = List.of(
            "seller", "sellerName", "seller_name", "shop", "shopName", "shop_name");

    public ParsedItem parse(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            throw com.rms.common.BizException.of(400, "请粘贴商品链接");
        }
        String url = normalizeUrl(rawUrl.trim());
        ParsedItem item = new ParsedItem();
        item.setSourceUrl(url);
        item.setQty(BigDecimal.ONE);
        item.setUnit("个");

        URI uri = parseUri(url);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
        Map<String, String> query = parseQuery(uri.getRawQuery());
        item.setSourcePlatform(platform(host, url.toLowerCase()));

        String title = first(query, TITLE_KEYS);
        if (!StringUtils.hasText(title)) title = titleFromPath(uri.getPath());
        String productId = first(query, ID_KEYS);
        String seller = first(query, SELLER_KEYS);
        BigDecimal price = parsePrice(first(query, PRICE_KEYS));

        item.setSourceTitle(blankToNull(title));
        item.setName(StringUtils.hasText(title) ? title : platformName(item.getSourcePlatform()) + "商品");
        item.setSpec(StringUtils.hasText(productId) ? "商品ID: " + productId : null);
        item.setEstUnitPrice(price);
        item.setSourcePrice(price);
        item.setSellerName(blankToNull(seller));
        item.setSellerRating(null);
        item.setConfidence(StringUtils.hasText(title) || price != null ? "MEDIUM" : "LOW");
        item.setHint(item.getConfidence().equals("LOW")
                ? "已识别平台和链接，商品名称/价格请手动补充"
                : "已从链接参数中提取可用字段，请核对后提交");
        return item;
    }

    private String normalizeUrl(String raw) {
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw;
        return "https://" + raw;
    }

    private URI parseUri(String url) {
        try {
            return URI.create(url);
        } catch (IllegalArgumentException e) {
            throw com.rms.common.BizException.of(400, "商品链接格式不正确");
        }
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> out = new LinkedHashMap<>();
        if (!StringUtils.hasText(rawQuery)) return out;
        for (String pair : rawQuery.split("&")) {
            if (pair.isBlank()) continue;
            int idx = pair.indexOf('=');
            String key = idx >= 0 ? pair.substring(0, idx) : pair;
            String val = idx >= 0 ? pair.substring(idx + 1) : "";
            out.put(decode(key), decode(val));
        }
        return out;
    }

    private String first(Map<String, String> query, List<String> keys) {
        for (String key : keys) {
            String v = query.get(key);
            if (StringUtils.hasText(v)) return v.trim();
        }
        for (Map.Entry<String, String> e : query.entrySet()) {
            for (String key : keys) {
                if (e.getKey().equalsIgnoreCase(key) && StringUtils.hasText(e.getValue())) {
                    return e.getValue().trim();
                }
            }
        }
        return null;
    }

    private String titleFromPath(String path) {
        if (!StringUtils.hasText(path)) return null;
        String[] parts = path.split("/");
        String last = parts.length == 0 ? "" : parts[parts.length - 1];
        int dot = last.lastIndexOf('.');
        if (dot > 0) last = last.substring(0, dot);
        last = decode(last).replace('-', ' ').replace('_', ' ').trim();
        if (last.matches("\\d+")) return null;
        return last.length() >= 2 ? last : null;
    }

    private BigDecimal parsePrice(String value) {
        if (!StringUtils.hasText(value)) return null;
        String normalized = value.replaceAll("[^0-9.]", "");
        if (!StringUtils.hasText(normalized)) return null;
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String platform(String host, String lowerUrl) {
        if (host.contains("taobao.com") || host.contains("tmall.com") || host.endsWith("tb.cn")) return "TAOBAO";
        if (host.contains("xianyu.com") || host.contains("goofish.com")) return "XIANYU";
        if (host.contains("jd.com") || host.endsWith("3.cn")) return "JD";
        if (host.contains("pinduoduo.com") || host.contains("yangkeduo.com") || lowerUrl.contains("pdd")) return "PDD";
        if (host.contains("1688.com")) return "ALI1688";
        return "OFFLINE";
    }

    private String platformName(String platform) {
        return switch (platform == null ? "" : platform) {
            case "TAOBAO" -> "淘宝";
            case "XIANYU" -> "咸鱼";
            case "JD" -> "京东";
            case "PDD" -> "拼多多";
            case "ALI1688" -> "1688";
            default -> "";
        };
    }

    private String decode(String value) {
        if (value == null) return null;
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    @Data
    public static class ParsedItem {
        private String name;
        private String spec;
        private BigDecimal qty;
        private String unit;
        private BigDecimal estUnitPrice;
        private String sourcePlatform;
        private String sourceUrl;
        private String sourceTitle;
        private BigDecimal sourcePrice;
        private String sellerName;
        private String sellerRating;
        private String confidence;
        private String hint;
    }
}
