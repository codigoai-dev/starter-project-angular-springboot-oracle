package app.backend;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/** Who is signed in. Return an object with only fields safe to send to the browser. Call your login feature here. */
@Component
class Session {
    Object user(HttpServletRequest request) {
        return null;
    }
}
