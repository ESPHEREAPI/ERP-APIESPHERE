package service_administration_api.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class AsacProfilesTest {
    private PropertySourcesPropertyResolver config(String profile, boolean withSecret) throws Exception {
        var sources = new MutablePropertySources();
        if (withSecret) sources.addLast(new MapPropertySource("test-environment",
                Map.of("ASAC_APP_ID", "synthetic-production-key")));
        var loader = new YamlPropertySourceLoader();
        for (String file : new String[]{"application-" + profile + ".yml", "application.yml"}) {
            for (var source : loader.load(file, new ClassPathResource(file))) sources.addLast(source);
        }
        return new PropertySourcesPropertyResolver(sources);
    }

    private void assertUrls(PropertySourcesPropertyResolver config, String host) {
        String base = "https://" + host + "/api/v1";
        assertEquals(base + "/productions", config.getProperty("api.external.url.production"));
        assertEquals(base + "/certificates/{ref}/suspend", config.getProperty("api.external.url.suspend"));
        assertEquals(base + "/certificates/{ref}/cancel", config.getProperty("api.external.url.cancel"));
        assertEquals(base + "/certificates/{ref}/reinstate", config.getProperty("api.external.url.reinstate"));
        assertEquals(base + "/transactions/statistics/usage", config.getProperty("api.external.url.statistics"));
        assertEquals(base + "/organizations/{organization}/stock/offices/{office}", config.getProperty("api.external.url.office-stock"));
        assertEquals(base + "/auth/tokens/app-key", config.getProperty("api.external.token"));
    }

    @Test void devUsesTestUrlsAndEmbeddedTestKey() throws Exception {
        var config = config("dev", false);
        assertUrls(config, "ppeatt-api.asac.cm");
        assertFalse(config.getRequiredProperty("api.X-App-Id").isBlank());
    }

    @Test void prodUsesProductionUrlsAndExternalKey() throws Exception {
        var config = config("prod", true);
        assertUrls(config, "eattestation-api.asac.cm");
        assertEquals("synthetic-production-key", config.getProperty("api.X-App-Id"));
    }

    @Test void prodCannotFallBackToTestKey() throws Exception {
        var config = config("prod", false);
        assertThrows(IllegalArgumentException.class, () -> config.getRequiredProperty("api.X-App-Id"));
    }
}
