package com.carle7.bpmonitor.auth;

/** The page to go back to after logging in (e.g. the reading an emailed reminder links to). */
public final class ReturnTo {

    /** Session attribute holding the path, set before redirecting to the identity provider. */
    public static final String ATTRIBUTE = "bpmonitor.returnTo";

    private ReturnTo() {
    }

    /** Only an in-app path: it is appended to the app's own base URL, so it can't point at another site. */
    public static boolean isSafe(String path) {
        if (path == null || path.length() > 500 || !path.startsWith("/") || path.startsWith("//")) {
            return false;
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c < 0x20 || c == '\\' || c == 0x7f) {
                return false;
            }
        }
        return true;
    }
}
