package core.backend;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

/** What a page loader receives. */
public record Context(Map<String, String> params, Map<String, String> query, Object user, HttpServletRequest request) {
}
