package org.xcore.plugin.service.map.inspect;

import io.avaje.inject.Bean;
import io.avaje.inject.Factory;
import org.xcore.plugin.startup.ShutdownOrder;

import java.time.Duration;

@Factory
public class MapInspectionBeans {

    /** One 30 s deadline covers headers, redirects and the body; files go to the system temp directory. */
    @Bean(destroyMethod = "close", destroyPriority = ShutdownOrder.DRAIN_STORAGE)
    public MapDownloader mapDownloader() {
        return new MapDownloader(Duration.ofSeconds(30), null);
    }
}
