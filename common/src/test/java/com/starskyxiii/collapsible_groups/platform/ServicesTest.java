package com.starskyxiii.collapsible_groups.platform;

import com.starskyxiii.collapsible_groups.platform.services.IPlatformHelper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class ServicesTest {
    @Test
    void loadsPlatformProviderWithoutThreadContextClassLoader() {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(null);
            assertInstanceOf(TestPlatformHelper.class, Services.load(IPlatformHelper.class));
        } finally {
            thread.setContextClassLoader(previous);
        }
    }
}
