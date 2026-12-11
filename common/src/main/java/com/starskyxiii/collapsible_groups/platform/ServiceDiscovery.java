package com.starskyxiii.collapsible_groups.platform;

import java.util.ServiceLoader;

/** Discovers providers using the service type's loader before consulting the thread context. */
public final class ServiceDiscovery {
    private ServiceDiscovery() {}

    public static <T> ServiceLoader<T> load(Class<T> serviceType) {
        ClassLoader loader = serviceType.getClassLoader();
        if (loader == null) {
            loader = Services.class.getClassLoader();
        }
        return loader == null ? ServiceLoader.load(serviceType) : ServiceLoader.load(serviceType, loader);
    }
}
