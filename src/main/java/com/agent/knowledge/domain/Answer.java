package com.agent.knowledge.domain;

import java.util.List;

public record Answer(
        String text,
        List<String> source,
        boolean formCache,
        long elapsedMs
) {
}
