package org.dynamisengine.literarynlp.provider;

/**
 * Service-provider interface root. A provider receives only its authorized subset through a
 * capability-specific interface and never gets mutable access to decisions or the journal.
 * Implementations may be listed by {@link ProviderCatalog#discover(ClassLoader)}; listing has no effect
 * on any result.
 */
public interface Provider {
    /** The provider's descriptor. */
    ProviderDescriptor descriptor();
}
