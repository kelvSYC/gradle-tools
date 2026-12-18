package com.kelvsyc.gradle.internal

import com.kelvsyc.gradle.providers.ContinuousIntegrationProviders
import org.gradle.api.model.ObjectFactory

object ContinuousIntegrationProvidersDelegate : AbstractCachingDelegate<ObjectFactory, ContinuousIntegrationProviders>({
    it.newInstance(ContinuousIntegrationProviders::class.java)
})
