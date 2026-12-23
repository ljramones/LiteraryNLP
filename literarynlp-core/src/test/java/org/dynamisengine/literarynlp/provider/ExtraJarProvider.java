package org.dynamisengine.literarynlp.provider;

import java.util.Set;

/** Stands for an extra jar on the class path: discoverable, never selected unless a plan names it. */
public final class ExtraJarProvider implements Provider {
    @Override
    public ProviderDescriptor descriptor() {
        return new ProviderDescriptor("example.extra.annotator", "9.9.9",
                ProviderDescriptor.Capability.LINGUISTIC_ANNOTATION, ProviderDescriptor.Locality.IN_PROCESS,
                ProviderDescriptor.Delay.INTERACTIVE, ProviderDescriptor.Authorization.OPT_IN,
                ProviderDescriptor.Determinism.DETERMINISTIC, Set.of("en"), new ProviderDescriptor.Limits(0, 0, 0),
                ProviderDescriptor.InputOrigin.SCOPED_PROJECTION, "none");
    }
}
