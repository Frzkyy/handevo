# ProGuard rules for Hand Hygiene Monitor
# Room entities and enum converters use explicit string codes; keep domain enums if minified later.
-keep enum id.handhygiene.monitor.domain.model.** { *; }
