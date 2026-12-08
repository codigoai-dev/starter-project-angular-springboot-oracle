package app.backend;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Every unhandled error or unknown URL ends here. Messages are fixed; details stay in the server log. */
@RestController
class Errors implements ErrorController {
    private final Pages pages;

    Errors(Pages pages) {
        this.pages = pages;
    }

    @RequestMapping("/error")
    ResponseEntity<Object> error(HttpServletRequest request) {
        int status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer code ? code : 404;
        String path = String.valueOf(request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI));
        if (path.startsWith("/api/")) {
            return ResponseEntity.status(status).body(Map.of("error", status == 404 ? "Not found" : "Request failed"));
        }
        int shown = status == 401 || status == 403 || status == 404 ? status : 500;
        return ResponseEntity.status(status).contentType(MediaType.valueOf("text/html;charset=UTF-8"))
                .body(pages.errorHtml(shown));
    }
}
