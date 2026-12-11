package com.starskyxiii.collapsible_groups.platform;

import java.util.Optional;
import java.util.ServiceLoader;

/** Discovers the first provider across the class loaders that may expose a service. */
public final class ServiceDiscovery {
    private ServiceDiscovery() {}

    /**
     * Searches the service type's loader, this class's loader, and the thread's context
     * loader in order. Each loader is tried at most once. A missing context loader
     * uses the JDK's default lookup. An invalid provider aborts the search.
     */
    public static <T> Optional<T> findFirst(Class<T> serviceType) {
        ClassLoader serviceLoader = serviceType.getClassLoader();
        if (serviceLoader != null) {
            Optional<T> provider = ServiceLoader.load(serviceType, serviceLoader).findFirst();
            if (provider.isPresent()) return provider;
        }

        ClassLoader moduleLoader = ServiceDiscovery.class.getClassLoader();
        if (moduleLoader != null && moduleLoader != serviceLoader) {
            Optional<T> provider = ServiceLoader.load(serviceType, moduleLoader).findFirst();
            if (provider.isPresent()) return provider;
        }

        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        ClassLoader effectiveContextLoader = contextLoader == null ? ClassLoader.getSystemClassLoader() : contextLoader;
        if (effectiveContextLoader != null && (effectiveContextLoader == serviceLoader || effectiveContextLoader == moduleLoader)) {
            return Optional.empty();
        }
        return (contextLoader == null ? ServiceLoader.load(serviceType) : ServiceLoader.load(serviceType, contextLoader))
                .findFirst();
    }
}
