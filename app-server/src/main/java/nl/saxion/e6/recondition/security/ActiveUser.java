package nl.saxion.e6.recondition.security;

/** Class for tracking the calling user. */
public class ActiveUser {
  private static final ThreadLocal<SecurityIdentity> userHolder = new ThreadLocal<>();

  public static void track(SecurityIdentity user) {
    userHolder.set(user);
  }

  public static void untrack() {
    userHolder.remove();
  }

  public static SecurityIdentity get() {
    return userHolder.get();
  }
}
