# Decisions

## 1. Rule engine pattern and extensibility

`DefaultPromotionEngine` owns the deterministic sequential evaluation pass and delegates rule-specific validation/calculation to package-private `RuleHandler` strategies registered by `RuleHandlerRegistry`. To add a rule type, add its enum value, implement one handler, and register it; the controller, mapper, and existing handlers do not need rule-specific branches. Each handler first creates a `RulePlan`, so the engine commits a state change only after the rule passes the gatekeepers and produces a positive discount.

## 2. Precision and rounding choices

All monetary inputs and intermediate prices use scale-2 `BigDecimal` values and `HALF_UP` rounding. Percentage discounts are rounded once at the specified line or cart level. Whenever one grant must be split, `PennyAllocator` converts the grant and weights to integer cents and uses largest remainder, breaking ties by original line/unit order. Every allocation is capped by its eligible base, preventing negative unit, line, or cart totals.

## 3. Edge cases handled vs deferred

The engine handles inclusive validity windows, inverted windows, deterministic sorting, unclaimed exclusive groups after skipped rules, type-specific configuration checks, running subtotals, non-stackable cart promotions, multi-line/multi-SKU buy-X-get-Y, bundle leftovers, zero-value discounts, and penny remainders. The supplied contract explicitly excludes persistence, authentication, tax, shipping, currency conversion, redemption limits, duplicate rule-ID rejection, and cross-rule optimization; those remain out of scope.

## 4. AI usage note

An AI assistant accelerated the initial decomposition into an orchestrator, rule handlers, unit state, and a reusable money allocator. I retained the README's deterministic one-pass semantics and reviewed the allocation and rule-interaction logic against concrete edge cases rather than accepting a generic optimization or a single-switch implementation.
