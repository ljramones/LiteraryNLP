package org.dynamisengine.literarynlp.provider;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.ServiceLoader;

/**
 * K7 discovery. Lists the descriptors of providers registered on a class loader, sorted by reference.
 * Discovery never instantiates a provider into a run and never changes a result: only
 * {@link ProviderPlan} selects.
 */
public final class ProviderCatalog {
    private ProviderCatalog() {
    }

    /** Descriptors of every registered provider, sorted by {@code id@version}. */
    public static List<ProviderDescriptor> discover(ClassLoader loader) {
        List<ProviderDescriptor> out = new ArrayList<>();
        for (Provider p : ServiceLoader.load(Provider.class, loader)) {
            out.add(p.descriptor());
        }
        out.sort(Comparator.comparing(ProviderDescriptor::ref));
        return List.copyOf(out);
    }
}
