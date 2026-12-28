# kotlinx.serialization keeps its generated serializers via the plugin's own rules.

# Anthropic SDK (Claude plan suggestions): OpenTelemetry references an annotation that is not needed at runtime.
-dontwarn com.google.auto.value.AutoValue
-dontwarn com.google.auto.value.AutoValue$*
