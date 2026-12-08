package app.backend;

import core.backend.Context;
import core.backend.Loader;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.json.JsonMapper;

/** Wiring for pages: one route per manifest page, plus robots, sitemap and the welcome page. */
@Configuration
class Pages {

    private final Site site;
    private final Session session;
    private final JsonMapper json;

    Pages(Site site, Session session, JsonMapper json) {
        this.site = site;
        this.session = session;
        this.json = json;
    }

    private record Page(String path, Map<String, Object> info, Loader loader) {
        boolean indexable() {
            return info.get("indexable") instanceof Boolean set ? set : "public".equals(info.get("area"));
        }
    }

    private static List<Page> pages(ApplicationContext context) {
        AutowireCapableBeanFactory beans = context.getAutowireCapableBeanFactory();
        List<Page> pages = new ArrayList<>();
        for (Manifests.Module module : Manifests.active()) {
            for (Map<String, Object> info : module.list("pages")) {
                Loader loader = null;
                if (info.get("loader") instanceof String name) {
                    try {
                        Class<?> type = Class.forName(module.javaPackage() + ".backend.loaders." + name);
                        loader = (Loader) beans.createBean(type);
                    } catch (ClassNotFoundException error) {
                        throw new IllegalStateException("Missing loader " + name + " in " + module.id(), error);
                    }
                }
                pages.add(new Page((String) info.get("path"), info, loader));
            }
        }
        // Fixed URLs first, then ones with [params].
        pages.sort(Comparator.comparing(page -> page.path().contains("[")));
        return pages;
    }

    @Bean
    RouterFunction<ServerResponse> pageRoutes(ApplicationContext context) {
        List<Page> pages = pages(context);
        RouterFunctions.Builder routes = RouterFunctions.route();
        get(routes, "/robots.txt", request -> text(MediaType.TEXT_PLAIN, site.isPrivate
                ? "User-agent: *\nDisallow: /\n"
                : "User-agent: *\nDisallow: /api/\nSitemap: " + site.url + "/sitemap.xml\n"));
        get(routes, "/sitemap.xml", request -> text(MediaType.APPLICATION_XML, sitemap(pages)));
        Path welcome = Path.of("welcome.html");
        // The bare-project manual. Delete welcome.html when you build the home page.
        if (Files.exists(welcome)) {
            get(routes, "/", request -> text(MediaType.TEXT_HTML, read(welcome)));
        }
        for (Page page : pages) {
            get(routes, page.path().replaceAll("\\[(\\w+)\\]", "{$1}"), request -> show(request, page));
        }
        // Without this, "/" would fall back to the empty index.html template.
        get(routes, "/", request -> send(request.servletRequest(), blank(404), null, Map.of()));
        get(routes, "/index.html", request -> send(request.servletRequest(), blank(404), null, Map.of()));
        return routes.build();
    }

    /** A page route also answers HEAD, which link checkers and crawlers use. */
    private static void get(RouterFunctions.Builder routes, String path, HandlerFunction<ServerResponse> handler) {
        routes.route(RequestPredicates.methods(HttpMethod.GET, HttpMethod.HEAD).and(RequestPredicates.path(path)), handler);
    }

    private String sitemap(List<Page> pages) {
        List<String> paths = new ArrayList<>();
        if (!site.isPrivate) {
            pages.stream().filter(p -> p.indexable() && !p.path().contains("[")).forEach(p -> paths.add(p.path()));
            paths.addAll(Sitemap.EXTRA);
        }
        StringBuilder urls = new StringBuilder();
        paths.forEach(path -> urls.append("<url><loc>").append(HtmlUtils.htmlEscape(site.url + path)).append("</loc></url>"));
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">"
                + urls + "</urlset>";
    }

    private ServerResponse show(ServerRequest request, Page page) {
        HttpServletRequest raw = request.servletRequest();
        try {
            Map<String, String> params = new LinkedHashMap<>(request.pathVariables());
            Object user = session.user(raw);
            Object data = page.loader() == null ? null
                    : page.loader().load(new Context(params, request.params().toSingleValueMap(), user, raw));
            Map<String, Object> meta = Map.of();
            if (data instanceof Map<?, ?> map && map.get("_meta") instanceof Map<?, ?> given) {
                Map<Object, Object> rest = new LinkedHashMap<>(map);
                rest.remove("_meta");
                data = rest;
                Map<String, Object> copy = new LinkedHashMap<>();
                given.forEach((key, value) -> copy.put((String) key, value));
                meta = copy;
            }
            return send(raw, state(200, page.path(), data, params, user), page, meta);
        } catch (ResponseStatusException error) {
            int status = error.getStatusCode().value();
            return send(raw, blank(status == 401 || status == 403 || status == 404 ? status : 500), null, Map.of());
        } catch (Exception error) {
            LoggerFactory.getLogger(Pages.class).error("Page failed: {}", page.path(), error);
            return send(raw, blank(500), null, Map.of());
        }
    }

    private static Map<String, Object> state(int status, String route, Object data, Map<String, String> params, Object user) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("status", status);
        state.put("route", route);
        state.put("data", data);
        state.put("params", params);
        state.put("user", user);
        return state;
    }

    static Map<String, Object> blank(int status) {
        return state(status, "", null, Map.of(), null);
    }

    private Map<String, Object> head(Page page, int status, String path, Map<String, Object> meta) {
        Map<String, Object> info = page == null ? Map.of() : page.info();
        boolean ok = status == 200;
        Object title = !ok ? "Error " + status : meta.getOrDefault("title", info.getOrDefault("title", info.get("label")));
        boolean indexable = meta.get("indexable") instanceof Boolean set ? set : page != null && page.indexable();
        Map<String, Object> head = new LinkedHashMap<>();
        head.put("title", !ok ? title : title == null ? site.name : title + " · " + site.name);
        head.put("description", meta.getOrDefault("description", info.getOrDefault("description", site.description)));
        head.put("canonical", ok && indexable && !site.isPrivate ? site.url + UriUtils.encodePath(path, "UTF-8") : null);
        return head;
    }

    private ServerResponse send(HttpServletRequest request, Map<String, Object> state, Page page, Map<String, Object> meta) {
        int status = (int) state.get("status");
        String path = URI.create(request.getRequestURI()).getPath();
        Map<String, Object> head = head(page, status, path, meta);
        // In-place navigation asks for the page's data instead of HTML.
        if (request.getHeader("x-page") != null) {
            return ServerResponse.status(status).header("x-page", "1").header("cache-control", "no-store")
                    .header("vary", "x-page").contentType(MediaType.APPLICATION_JSON)
                    .body(json.writeValueAsString(Map.of("state", state, "head", head)));
        }
        return ServerResponse.status(status).header("vary", "x-page").contentType(MediaType.valueOf("text/html;charset=UTF-8"))
                .body(html(state, head));
    }

    private String html(Map<String, Object> state, Map<String, Object> head) {
        StringBuilder tags = new StringBuilder("<title>").append(escape(head.get("title"))).append("</title>\n  ")
                .append("<meta name=\"description\" content=\"").append(escape(head.get("description"))).append("\">\n  ")
                .append(head.get("canonical") == null ? "<meta name=\"robots\" content=\"noindex, nofollow\">"
                        : "<link rel=\"canonical\" href=\"" + escape(head.get("canonical")) + "\">");
        // `npm run dev` leaves dist/head.html and dist/pages out; Angular then draws everything in the browser.
        String template = read(Path.of("dist/client/index.html"));
        String body = "";
        if (Files.exists(Path.of("dist/head.html"))) tags.append(read(Path.of("dist/head.html")));
        Path prebuilt = Path.of("dist/pages", UriUtils.encode((String) state.get("route"), "UTF-8") + ".html");
        if ((int) state.get("status") == 200 && state.get("user") == null && Files.isRegularFile(prebuilt)) {
            body = read(prebuilt);
        }
        String data = json.writeValueAsString(state).replace("<", "\\u003c");
        return template.replace("<!--head-->", tags).replace("<!--app-->", body)
                .replace("<!--state-->", "<script type=\"application/json\" id=\"state\">" + data + "</script>");
    }

    ServerResponse error(HttpServletRequest request, int status) {
        return send(request, blank(status), null, Map.of());
    }

    String errorHtml(int status) {
        return html(blank(status), head(null, status, "/", Map.of()));
    }

    private static String escape(Object value) {
        return HtmlUtils.htmlEscape(String.valueOf(value), "UTF-8");
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static ServerResponse text(MediaType type, String body) {
        return ServerResponse.ok().contentType(new MediaType(type, java.nio.charset.StandardCharsets.UTF_8)).body(body);
    }
}
