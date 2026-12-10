package tl.elisensa.shared;

/** A service the request needs (storage, virus scanner) is down. Answered as 503 with a translation key. */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String key, Throwable cause) {
        super(key, cause);
    }
}
