package app.money.auth;

/** Told inside the app only, so that other parts can make their own keys from the new password. Not a record: a record would show the password in a log. */
public final class PasswordChanged {
    private final String password;

    PasswordChanged(String password) {
        this.password = password;
    }

    public String password() {
        return password;
    }
}
