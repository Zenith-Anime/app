package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.BalancedTranslation
import com.ineedmypills.zenith.provider.model.ProviderResult

/**
 * Capability interface for balancer providers that normalize raw translation/voiceover names,
 * classify their type (Original / Subtitles / Voiceover / Dub), and supply studio logos.
 */
public interface BalancerProvider : ZenithProvider {
    public suspend fun resolveTranslations(
        rawNames: List<String>,
    ): ProviderResult<Map<String, BalancedTranslation>>
}
