package app.backend;

import java.util.List;

final class Sitemap {
    /** Paths the manifests can't list, such as one per article of a [slug] page: List.of("/docs/start"). */
    static final List<String> EXTRA = List.of();

    private Sitemap() {
    }
}
