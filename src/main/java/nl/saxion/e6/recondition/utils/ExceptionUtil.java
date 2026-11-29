package nl.saxion.e6.recondition.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ExceptionUtil {
  private ExceptionUtil() {
    // No instances allowed
  }

  public static String[] unwindException(Throwable exc) {
    return unwindException(null, exc);
  }

  public static List<Throwable> listCauses(Throwable exc) {
    return Stream.iterate(exc.getCause(), Objects::nonNull, Throwable::getCause)
        .collect(Collectors.toList());
  }

  public static String[] unwindException(String msg, Throwable exc) {
    return unwindException(msg, exc, Throwable::toString);
  }

  public static String[] unwindExceptionMessage(String msg, Throwable exc) {
    return unwindException(msg, exc, Throwable::getLocalizedMessage);
  }

  static String[] unwindException(
      String msg, Throwable exc, Function<Throwable, String> extractor) {
    List<String> messages = new ArrayList<>();
    if (msg != null) {
      messages.add(msg);
    }
    Throwable t = exc;
    while (t != null) {
      messages.add(extractor.apply(t));
      if (t.getCause() == null) {
        break;
      }
      t = t.getCause();
    }
    return messages.toArray(new String[0]);
  }

  public static String unwindExceptionLocalized(String msg, Throwable exc) {
    StringBuilder sb = new StringBuilder(msg == null ? "" : msg + ": ");
    Throwable t = exc;
    while (t != null) {
      sb.append(t.getLocalizedMessage());
      if (t.getCause() == null) {
        break;
      }
      t = t.getCause();
      sb.append(", ");
    }
    return sb.toString();
  }

  public static String unwindExceptionAsHtml(Throwable exc) {
    StringBuilder sb = new StringBuilder();
    Throwable t = exc;
    while (t != null) {
      sb.append(t.getMessage());
      if (t.getCause() == null) {
        break;
      }
      t = t.getCause();
      sb.append("<br/>Caused by: ");
    }
    return sb.toString();
  }
}
