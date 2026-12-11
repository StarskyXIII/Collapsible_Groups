package com.starskyxiii.collapsible_groups.platform;

import com.starskyxiii.collapsible_groups.platform.services.IConfigProvider;
import com.starskyxiii.collapsible_groups.platform.services.IPlatformHelper;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.*;

class ServicesTest {
    @TempDir Path fixtures;

    @Test
    void loadsWithNullThreadContextClassLoader() throws Exception {
        verifyServicesLoad(null);
    }

    @Test
    void loadsWithSystemThreadContextClassLoader() throws Exception {
        verifyServicesLoad(ClassLoader.getSystemClassLoader());
    }

    @Test
    void fallsBackToModuleLoaderWhenServiceLoaderHasNoProvider() throws Exception {
        Path spi = fixtures.resolve("spi");
        Path providers = fixtures.resolve("providers");
        copyClass(spi, DiscoveryProbe.class);
        register(providers, DiscoveryProbe.class, DiscoveryProbe.Provider.class);
        assertSystemCannotDiscoverProbe();

        try (var parent = loader(ClassLoader.getPlatformClassLoader(), url(spi));
             var module = loader(parent, outputOf(ServiceDiscovery.class), url(providers))) {
            assertProbeProvider(module, discover(parent, module, ClassLoader.getSystemClassLoader()));
        }
    }

    @Test
    void fallsBackToChildThreadContextLoaderWhenOtherLoadersHaveNoProvider() throws Exception {
        Path spi = fixtures.resolve("spi");
        Path providers = fixtures.resolve("providers");
        copyClass(spi, DiscoveryProbe.class);
        register(providers, DiscoveryProbe.class, DiscoveryProbe.Provider.class);
        assertSystemCannotDiscoverProbe();

        try (var parent = loader(ClassLoader.getPlatformClassLoader(), url(spi));
             var module = loader(parent, outputOf(ServiceDiscovery.class));
             var context = loader(module, url(providers))) {
            assertProbeProvider(context, discover(parent, module, context));
        }
    }

    private void verifyServicesLoad(ClassLoader contextLoader) throws Exception {
        copyClass(fixtures, DiscoveryProbe.class);
        register(fixtures, DiscoveryProbe.class, DiscoveryProbe.Provider.class);
        register(fixtures, IPlatformHelper.class, TestPlatformHelper.class);
        register(fixtures, IConfigProvider.class, TestConfigProvider.class);
        assertSystemCannotDiscoverProbe();

        LoggerFactory.getILoggerFactory();
        URL[] contents = {outputOf(Services.class), url(fixtures), outputOf(ItemStack.class)};
        try (var isolated = new URLClassLoader(contents, ClassLoader.getPlatformClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                // Share logging with the test JVM so its own SPI does not affect this fixture.
                return name.startsWith("org.slf4j.") ? LoggerFactory.class.getClassLoader().loadClass(name)
                        : super.loadClass(name, resolve);
            }
        }) {
            Class<?> serviceType = isolated.loadClass(DiscoveryProbe.class.getName());
            Method load = isolated.loadClass(Services.class.getName()).getMethod("load", Class.class);
            assertSame(isolated, serviceType.getClassLoader());
            assertProbeProvider(isolated, invoke(contextLoader, load, serviceType));
        }
    }

    private static Object discover(ClassLoader spi, ClassLoader module, ClassLoader context) throws Exception {
        Class<?> serviceType = spi.loadClass(DiscoveryProbe.class.getName());
        Method findFirst = module.loadClass(ServiceDiscovery.class.getName()).getMethod("findFirst", Class.class);
        assertSame(spi, serviceType.getClassLoader());
        assertSame(module, findFirst.getDeclaringClass().getClassLoader());
        return ((Optional<?>) invoke(context, findFirst, serviceType)).orElseThrow();
    }

    private static Object invoke(ClassLoader context, Method method, Class<?> serviceType) throws Exception {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(context);
            return method.invoke(null, serviceType);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    private static void assertProbeProvider(ClassLoader expectedLoader, Object provider) throws Exception {
        assertSame(expectedLoader.loadClass(DiscoveryProbe.Provider.class.getName()), provider.getClass());
        assertSame(expectedLoader, provider.getClass().getClassLoader());
    }

    private static void assertSystemCannotDiscoverProbe() {
        ClassLoader system = ClassLoader.getSystemClassLoader();
        assertNull(system.getResource(descriptor(DiscoveryProbe.class)));
        assertTrue(ServiceLoader.load(DiscoveryProbe.class, system).findFirst().isEmpty());
    }

    private static void register(Path root, Class<?> serviceType, Class<?> provider) throws IOException {
        copyClass(root, provider);
        Path descriptor = root.resolve(descriptor(serviceType));
        Files.createDirectories(descriptor.getParent());
        Files.writeString(descriptor, provider.getName() + "\n");
    }

    private static String descriptor(Class<?> serviceType) {
        return "META-INF/services/" + serviceType.getName();
    }

    private static void copyClass(Path root, Class<?> type) throws IOException {
        String resource = type.getName().replace('.', '/') + ".class";
        Path target = root.resolve(resource);
        Files.createDirectories(target.getParent());
        try (var input = type.getResourceAsStream("/" + resource)) {
            assertNotNull(input, resource);
            Files.copy(input, target);
        }
    }

    private static URL outputOf(Class<?> type) {
        return type.getProtectionDomain().getCodeSource().getLocation();
    }

    private static URL url(Path path) throws IOException {
        return path.toUri().toURL();
    }

    private static URLClassLoader loader(ClassLoader parent, URL... contents) {
        return new URLClassLoader(contents, parent);
    }
}
