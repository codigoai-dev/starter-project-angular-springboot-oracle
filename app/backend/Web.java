package app.backend;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class Web implements WebMvcConfigurer {

    /** Puts each API handler under the path its manifest gives it. */
    @Override
    public void configurePathMatch(PathMatchConfigurer paths) {
        for (Manifests.Module module : Manifests.active()) {
            for (Map<String, Object> api : module.list("api")) {
                String type = module.javaPackage() + ".backend.api." + api.get("handler");
                paths.addPathPrefix(((String) api.get("path")).replaceAll("\\[(\\w+)\\]", "{$1}"),
                        handler -> handler.getName().equals(type));
            }
        }
    }

    /**
     * Refuses changes sent from another website. The sender must match this request's scheme, host and port,
     * or the site's public address (which covers a proxy that handles HTTPS in front of the app).
     */
    @Bean
    OncePerRequestFilter sameOrigin(Site site) {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                String origin = request.getHeader("origin");
                boolean safe = java.util.List.of("GET", "HEAD", "OPTIONS").contains(request.getMethod());
                if (!safe && origin != null && request.getRequestURI().startsWith("/api/")) {
                    String from = originOf(origin);
                    if (from == null || !(from.equals(originOf(request.getScheme() + "://" + request.getHeader("host")))
                            || from.equals(originOf(site.url)))) {
                        response.sendError(403);
                        return;
                    }
                }
                chain.doFilter(request, response);
            }
        };
    }

    /** scheme://host[:port], without a default port; null if it is not an address. */
    private static String originOf(String address) {
        try {
            URI uri = URI.create(address);
            if (uri.getScheme() == null || uri.getHost() == null) return null;
            int standard = uri.getScheme().equalsIgnoreCase("https") ? 443 : 80;
            String port = uri.getPort() == -1 || uri.getPort() == standard ? "" : ":" + uri.getPort();
            return (uri.getScheme() + "://" + uri.getHost() + port).toLowerCase();
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}
