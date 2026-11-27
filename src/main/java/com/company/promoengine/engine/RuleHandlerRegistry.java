package com.company.promoengine.engine;

import com.company.promoengine.domain.RuleType;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Immutable dispatch table; the application still exposes only one PromotionEngine bean. */
final class RuleHandlerRegistry {
    private final Map<RuleType, RuleHandler> handlers;

    RuleHandlerRegistry(List<RuleHandler> handlerList) {
        EnumMap<RuleType, RuleHandler> map = new EnumMap<>(RuleType.class);
        for (RuleHandler handler : handlerList) map.put(handler.supportedType(), handler);
        this.handlers = Map.copyOf(map);
    }

    RuleHandler find(RuleType type) { return type == null ? null : handlers.get(type); }
}
