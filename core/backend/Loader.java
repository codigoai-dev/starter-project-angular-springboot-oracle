package core.backend;

/**
 * Returns a page's data. It is sent to the browser as JSON, so return only what the page may show.
 * To show an error page: throw new ResponseStatusException(HttpStatus.NOT_FOUND) (or UNAUTHORIZED, FORBIDDEN).
 * Constructor parameters are injected, for example a JdbcClient.
 */
public interface Loader {
    Object load(Context context) throws Exception;
}
