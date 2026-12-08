package app.backend;

import java.nio.file.Path;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** core/site.json, with SITE_URL overriding the url. */
@Component
class Site {
    final String name;
    final String description;
    final String url;
    final boolean isPrivate;

    Site(Environment env) {
        Map<String, Object> site = Manifests.json(Path.of("core/site.json"));
        name = (String) site.get("name");
        description = (String) site.get("description");
        // Spring's Environment covers both .env and real environment variables.
        url = env.getProperty("SITE_URL", (String) site.get("url")).replaceAll("/$", "");
        isPrivate = "private".equals(site.get("mode"));
    }
}
