package com.itye.shorturl.util;

import com.google.common.hash.BloomFilter;
import com.google.common.hash.Funnels;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class BloomFilterManager {

    private BloomFilter<String> bloomFilter;


    // 配置参数：预期100万数据，误判率0.1%
    private static final long EXPECTED_INSERTIONS = 1000000L;
    private static final double FPP = 0.001;
    @PostConstruct
    public void init() {
        // 创建布隆过滤器
        this.bloomFilter = BloomFilter.create(
                Funnels.stringFunnel(StandardCharsets.UTF_8),
                EXPECTED_INSERTIONS,
                FPP
        );
    }
    public void put(String element) {
        if (element != null) {
            bloomFilter.put(element);
        }
    }
    public boolean mightContain(String element) {
        if (element == null) {
            return false;
        }
        return bloomFilter.mightContain(element);
    }
}
