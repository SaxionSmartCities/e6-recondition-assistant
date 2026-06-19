package nl.saxion.e6.recondition.utils;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

/**
 * Utilities for manipulating a URL.
 *
 * @author Jaap Reitsma
 */
public class URIHelper {
  // From rfc3986: https://www.rfc-editor.org/rfc/rfc3986 section 2.2

  // Unreserved: unreserved  = ALPHA / DIGIT / "-" / "." / "_" / "~"

  // General delimiters, used to distinguish between main components of a URI
  public static final byte[] GEN_DELIMS = new byte[] {':', '/', '?', '#', '[', ']', '@'};
  // Some sub delimiters, validity depends on the component in the uri
  public static final byte[] SUB_DELIMS =
      new byte[] {'!', '$', '&', '\'', '(', ')', '*', '+', ',', ';', '='};
  public static final byte[] RESERVED_CHARS =
      new byte[] {
        ' ', '"', '<', '>',
        '#', '%', '|', '!',
        '*', '\'', '(', ')',
        ';', ':', '@', '&',
        '=', '+', '$', ',',
        '/', '?', '%', '#',
        '[', ']'
      };

  public static String merge(String server, String endpoint) throws URISyntaxException {
    URI serverUrl = new URI(server);
    URI endpointUrl = new URI(endpoint);
    String endpointPath = Objects.requireNonNullElse(endpointUrl.getPath(), "");
    if (endpointPath.startsWith("/")) {
      endpointPath = endpointPath.substring(1);
    }
    String serverPath = Objects.requireNonNullElse(serverUrl.getPath(), "");
    if (serverPath.endsWith("/")) {
      serverPath = serverPath.substring(0, serverPath.length() - 1);
    }
    String endpointQuery = Objects.requireNonNullElse(endpointUrl.getQuery(), "");
    String serverQuery = Objects.requireNonNullElse(serverUrl.getQuery(), "");
    String newPath = String.format("%s/%s", serverPath, endpointPath);
    String newQuery =
        String.format(
            "%s%s%s",
            serverQuery,
            !serverQuery.isEmpty() && !endpointQuery.isEmpty() ? "&" : "",
            endpointQuery);
    if (newQuery.isEmpty()) {
      newQuery = null;
    }
    URI result =
        new URI(
            serverUrl.getScheme(),
            serverUrl.getUserInfo(),
            serverUrl.getHost(),
            serverUrl.getPort(),
            newPath,
            newQuery,
            endpointUrl.getFragment());
    return result.toString();
  }

  //	/**
  //	 * Replacement for the standard UrlEncoder. That class is intended for forms, the encoding is
  // not entirely correct.
  //	 * For example, the use of the '+' for a space in a path segment is not correct.
  //	 * @param path The path fragment to encode (without forward slash).
  //	 * @param charset The character set to use.
  //	 * @return The encode path.
  //	 * @throws EncoderException
  //	 */
  //	public static String encodePath(String path, Charset charset) {
  //		byte[] encodedBytes = null;
  //		try {
  //			PercentCodec pc = new PercentCodec(RESERVED_CHARS, false);
  //			encodedBytes = pc.encode(path.getBytes(charset));
  //		} catch (EncoderException e) {
  //			throw new IllegalArgumentException("Cannot encode: " + path, e);
  //		}
  //		return new String(encodedBytes, charset);
  //	}

  /**
   * Copied from spring web HierarchicalUriComponents.
   *
   * <p>Encode the given source into an encoded String using the rules specified by the given
   * component and with the given options.
   *
   * @param source the source String
   * @param charset the encoding of the source String
   * @param type the URI component for the source
   * @return the encoded URI
   * @throws IllegalArgumentException when the given value is not a valid URI component
   */
  static String encodeUriComponent(String source, Charset charset, Type type) {
    if (source == null || source.isEmpty()) {
      return source;
    }

    byte[] bytes = source.getBytes(charset);
    boolean original = true;
    for (byte b : bytes) {
      if (!type.isAllowed(b)) {
        original = false;
        break;
      }
    }
    if (original) {
      return source;
    }

    ByteArrayOutputStream baos = new ByteArrayOutputStream(bytes.length);
    for (byte b : bytes) {
      if (type.isAllowed(b)) {
        baos.write(b);
      } else {
        baos.write('%');
        char hex1 = Character.toUpperCase(Character.forDigit((b >> 4) & 0xF, 16));
        char hex2 = Character.toUpperCase(Character.forDigit(b & 0xF, 16));
        baos.write(hex1);
        baos.write(hex2);
      }
    }
    return baos.toString(charset);
  }

  /**
   * Encode the given source into an encoded String using the rules specified by the given component
   * and with the given options.
   *
   * @param source the source String
   * @param encoding the encoding of the source String
   * @param type the URI component for the source
   * @return the encoded URI
   * @throws IllegalArgumentException when the given value is not a valid URI component
   */
  static String encodeUriComponent(String source, String encoding, Type type) {
    return encodeUriComponent(source, Charset.forName(encoding), type);
  }

  /**
   * Encode the given URI scheme with the given encoding.
   *
   * @param scheme the scheme to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded scheme
   */
  public static String encodeScheme(String scheme, String encoding) {
    return encode(scheme, encoding, Type.SCHEME);
  }

  /**
   * Encode the given URI scheme with the given encoding.
   *
   * @param scheme the scheme to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded scheme
   * @since 5.0
   */
  public static String encodeScheme(String scheme, Charset charset) {
    return encode(scheme, charset, Type.SCHEME);
  }

  /**
   * Encode the given URI authority with the given encoding.
   *
   * @param authority the authority to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded authority
   */
  public static String encodeAuthority(String authority, String encoding) {
    return encode(authority, encoding, Type.AUTHORITY);
  }

  /**
   * Encode the given URI authority with the given encoding.
   *
   * @param authority the authority to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded authority
   * @since 5.0
   */
  public static String encodeAuthority(String authority, Charset charset) {
    return encode(authority, charset, Type.AUTHORITY);
  }

  /**
   * Encode the given URI user info with the given encoding.
   *
   * @param userInfo the user info to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded user info
   */
  public static String encodeUserInfo(String userInfo, String encoding) {
    return encode(userInfo, encoding, Type.USER_INFO);
  }

  /**
   * Encode the given URI user info with the given encoding.
   *
   * @param userInfo the user info to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded user info
   * @since 5.0
   */
  public static String encodeUserInfo(String userInfo, Charset charset) {
    return encode(userInfo, charset, Type.USER_INFO);
  }

  /**
   * Encode the given URI host with the given encoding.
   *
   * @param host the host to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded host
   */
  public static String encodeHost(String host, String encoding) {
    return encode(host, encoding, Type.HOST_IPV4);
  }

  /**
   * Encode the given URI host with the given encoding.
   *
   * @param host the host to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded host
   * @since 5.0
   */
  public static String encodeHost(String host, Charset charset) {
    return encode(host, charset, Type.HOST_IPV4);
  }

  /**
   * Encode the given URI port with the given encoding.
   *
   * @param port the port to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded port
   */
  public static String encodePort(String port, String encoding) {
    return encode(port, encoding, Type.PORT);
  }

  /**
   * Encode the given URI port with the given encoding.
   *
   * @param port the port to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded port
   * @since 5.0
   */
  public static String encodePort(String port, Charset charset) {
    return encode(port, charset, Type.PORT);
  }

  /**
   * Encode the given URI path with the given encoding.
   *
   * @param path the path to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded path
   */
  public static String encodePath(String path, String encoding) {
    return encode(path, encoding, Type.PATH);
  }

  /**
   * Encode the given URI path with the given encoding.
   *
   * @param path the path to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded path
   * @since 5.0
   */
  public static String encodePath(String path, Charset charset) {
    return encode(path, charset, Type.PATH);
  }

  /**
   * Encode the given URI path segment with the given encoding.
   *
   * @param segment the segment to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded segment
   */
  public static String encodePathSegment(String segment, String encoding) {
    return encode(segment, encoding, Type.PATH_SEGMENT);
  }

  /**
   * Encode the given URI path segment with the given encoding.
   *
   * @param segment the segment to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded segment
   * @since 5.0
   */
  public static String encodePathSegment(String segment, Charset charset) {
    return encode(segment, charset, Type.PATH_SEGMENT);
  }

  /**
   * Encode the given URI query with the given encoding.
   *
   * @param query the query to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded query
   */
  public static String encodeQuery(String query, String encoding) {
    return encode(query, encoding, Type.QUERY);
  }

  /**
   * Encode the given URI query with the given encoding.
   *
   * @param query the query to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded query
   * @since 5.0
   */
  public static String encodeQuery(String query, Charset charset) {
    return encode(query, charset, Type.QUERY);
  }

  /**
   * Encode the given URI query parameter with the given encoding.
   *
   * @param queryParam the query parameter to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded query parameter
   */
  public static String encodeQueryParam(String queryParam, String encoding) {
    return encode(queryParam, encoding, Type.QUERY_PARAM);
  }

  /**
   * Encode the given URI query parameter with the given encoding.
   *
   * @param queryParam the query parameter to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded query parameter
   * @since 5.0
   */
  public static String encodeQueryParam(String queryParam, Charset charset) {
    return encode(queryParam, charset, Type.QUERY_PARAM);
  }

  //	/**
  //	 * Encode the query parameters from the given {@code MultiValueMap} with UTF-8.
  //	 * <p>This can be used with {@link UriComponentsBuilder#queryParams(MultiValueMap)}
  //	 * when building a URI from an already encoded template.
  //	 * <pre class="code">{@code
  //	 * MultiValueMap<String, String> params = new LinkedMultiValueMap<>(2);
  //	 * // add to params...
  //	 *
  //	 * ServletUriComponentsBuilder.fromCurrentRequest()
  //	 *         .queryParams(UriUtils.encodeQueryParams(params))
  //	 *         .build(true)
  //	 *         .toUriString();
  //	 * }</pre>
  //	 * @param params the parameters to encode
  //	 * @return a new {@code MultiValueMap} with the encoded names and values
  //	 * @since 5.2.3
  //	 */
  //	public static MultiValueMap<String, String> encodeQueryParams(MultiValueMap<String, String>
  // params) {
  //		Charset charset = StandardCharsets.UTF_8;
  //		MultiValueMap<String, String> result = new LinkedMultiValueMap<>(params.size());
  //		for (Map.Entry<String, List<String>> entry : params.entrySet()) {
  //			for (String value : entry.getValue()) {
  //				result.add(encodeQueryParam(entry.getKey(), charset), encodeQueryParam(value, charset));
  //			}
  //		}
  //		return result;
  //	}

  /**
   * Encode the given URI fragment with the given encoding.
   *
   * @param fragment the fragment to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded fragment
   */
  public static String encodeFragment(String fragment, String encoding) {
    return encode(fragment, encoding, Type.FRAGMENT);
  }

  /**
   * Encode the given URI fragment with the given encoding.
   *
   * @param fragment the fragment to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded fragment
   * @since 5.0
   */
  public static String encodeFragment(String fragment, Charset charset) {
    return encode(fragment, charset, Type.FRAGMENT);
  }

  /**
   * Variant of {@link #encode(String, Charset)} with a String charset.
   *
   * @param source the String to be encoded
   * @param encoding the character encoding to encode to
   * @return the encoded String
   */
  public static String encode(String source, String encoding) {
    return encode(source, encoding, Type.URI);
  }

  /**
   * Encode all characters that are either illegal, or have any reserved meaning, anywhere within a
   * URI, as defined in <a href="https://tools.ietf.org/html/rfc3986">RFC 3986</a>. This is useful
   * to ensure that the given String will be preserved as-is and will not have any o impact on the
   * structure or meaning of the URI.
   *
   * @param source the String to be encoded
   * @param charset the character encoding to encode to
   * @return the encoded String
   * @since 5.0
   */
  public static String encode(String source, Charset charset) {
    return encode(source, charset, Type.URI);
  }

  //	/**
  //	 * Convenience method to apply {@link #encode(String, Charset)} to all
  //	 * given URI variable values.
  //	 * @param uriVariables the URI variable values to be encoded
  //	 * @return the encoded String
  //	 * @since 5.0
  //	 */
  //	public static Map<String, String> encodeUriVariables(Map<String, ?> uriVariables) {
  //		Map<String, String> result = CollectionUtils.newLinkedHashMap(uriVariables.size());
  //		uriVariables.forEach((key, value) -> {
  //			String stringValue = (value != null ? value.toString() : "");
  //			result.put(key, encode(stringValue, StandardCharsets.UTF_8));
  //		});
  //		return result;
  //	}

  /**
   * Convenience method to apply {@link #encode(String, Charset)} to all given URI variable values.
   *
   * @param uriVariables the URI variable values to be encoded
   * @return the encoded String
   * @since 5.0
   */
  public static Object[] encodeUriVariables(Object... uriVariables) {
    return Arrays.stream(uriVariables)
        .map(
            value -> {
              String stringValue = (value != null ? value.toString() : "");
              return encode(stringValue, StandardCharsets.UTF_8);
            })
        .toArray();
  }

  private static String encode(String scheme, String encoding, Type type) {
    return encodeUriComponent(scheme, encoding, type);
  }

  private static String encode(String scheme, Charset charset, Type type) {
    return encodeUriComponent(scheme, charset, type);
  }

  /**
   * Extract the file extension from the given URI path.
   *
   * @param path the URI path (e.g. "/products/index.html")
   * @return the extracted file extension (e.g. "html")
   * @since 4.3.2
   */
  public static String extractFileExtension(String path) {
    int end = path.indexOf('?');
    int fragmentIndex = path.indexOf('#');
    if (fragmentIndex != -1 && (end == -1 || fragmentIndex < end)) {
      end = fragmentIndex;
    }
    if (end == -1) {
      end = path.length();
    }
    int begin = path.lastIndexOf('/', end) + 1;
    int paramIndex = path.indexOf(';', begin);
    end = (paramIndex != -1 && paramIndex < end ? paramIndex : end);
    int extIndex = path.lastIndexOf('.', end);
    if (extIndex != -1 && extIndex >= begin) {
      return path.substring(extIndex + 1, end);
    }
    return null;
  }

  /**
   * Enumeration used to identify the allowed characters per URI component.
   *
   * <p>Contains methods to indicate whether a given character is valid in a specific URI component.
   *
   * @see <a href="https://tools.ietf.org/html/rfc3986">RFC 3986</a>
   * @see
   *     <a href="https://github.com/spring-projects/spring-framework/blob/main/spring-web/src/main/java/org/springframework/web/util/HierarchicalUriComponents.java">...</a>
   */
  enum Type {
    SCHEME {
      @Override
      public boolean isAllowed(int c) {
        return isAlpha(c) || isDigit(c) || '+' == c || '-' == c || '.' == c;
      }
    },
    AUTHORITY {
      @Override
      public boolean isAllowed(int c) {
        return isUnreserved(c) || isSubDelimiter(c) || ':' == c || '@' == c;
      }
    },
    USER_INFO {
      @Override
      public boolean isAllowed(int c) {
        return isUnreserved(c) || isSubDelimiter(c) || ':' == c;
      }
    },
    HOST_IPV4 {
      @Override
      public boolean isAllowed(int c) {
        return isUnreserved(c) || isSubDelimiter(c);
      }
    },
    HOST_IPV6 {
      @Override
      public boolean isAllowed(int c) {
        return isUnreserved(c) || isSubDelimiter(c) || '[' == c || ']' == c || ':' == c;
      }
    },
    PORT {
      @Override
      public boolean isAllowed(int c) {
        return isDigit(c);
      }
    },
    PATH {
      @Override
      public boolean isAllowed(int c) {
        return isPchar(c) || '/' == c;
      }
    },
    PATH_SEGMENT {
      @Override
      public boolean isAllowed(int c) {
        return isPchar(c);
      }
    },
    QUERY {
      @Override
      public boolean isAllowed(int c) {
        return isPchar(c) || '/' == c || '?' == c;
      }
    },
    QUERY_PARAM {
      @Override
      public boolean isAllowed(int c) {
        if ('=' == c || '&' == c) {
          return false;
        } else {
          return isPchar(c) || '/' == c || '?' == c;
        }
      }
    },
    FRAGMENT {
      @Override
      public boolean isAllowed(int c) {
        return isPchar(c) || '/' == c || '?' == c;
      }
    },
    URI {
      @Override
      public boolean isAllowed(int c) {
        return isUnreserved(c);
      }
    };

    /**
     * Indicates whether the given character is allowed in this URI component.
     *
     * @return {@code true} if the character is allowed; {@code false} otherwise
     */
    public abstract boolean isAllowed(int c);

    /**
     * Indicates whether the given character is in the {@code ALPHA} set.
     *
     * @see <a href="https://www.ietf.org/rfc/rfc3986.txt">RFC 3986, appendix A</a>
     */
    protected boolean isAlpha(int c) {
      return (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z');
    }

    /**
     * Indicates whether the given character is in the {@code DIGIT} set.
     *
     * @see <a href="https://www.ietf.org/rfc/rfc3986.txt">RFC 3986, appendix A</a>
     */
    protected boolean isDigit(int c) {
      return (c >= '0' && c <= '9');
    }

    /**
     * Indicates whether the given character is in the {@code gen-delims} set.
     *
     * @see <a href="https://www.ietf.org/rfc/rfc3986.txt">RFC 3986, appendix A</a>
     */
    protected boolean isGenericDelimiter(int c) {
      return (':' == c || '/' == c || '?' == c || '#' == c || '[' == c || ']' == c || '@' == c);
    }

    /**
     * Indicates whether the given character is in the {@code sub-delims} set.
     *
     * @see <a href="https://www.ietf.org/rfc/rfc3986.txt">RFC 3986, appendix A</a>
     */
    protected boolean isSubDelimiter(int c) {
      return ('!' == c || '$' == c || '&' == c || '\'' == c || '(' == c || ')' == c || '*' == c
          || '+' == c || ',' == c || ';' == c || '=' == c);
    }

    /**
     * Indicates whether the given character is in the {@code reserved} set.
     *
     * @see <a href="https://www.ietf.org/rfc/rfc3986.txt">RFC 3986, appendix A</a>
     */
    protected boolean isReserved(int c) {
      return (isGenericDelimiter(c) || isSubDelimiter(c));
    }

    /**
     * Indicates whether the given character is in the {@code unreserved} set.
     *
     * @see <a href="https://www.ietf.org/rfc/rfc3986.txt">RFC 3986, appendix A</a>
     */
    protected boolean isUnreserved(int c) {
      return (isAlpha(c) || isDigit(c) || '-' == c || '.' == c || '_' == c || '~' == c);
    }

    /**
     * Indicates whether the given character is in the {@code pchar} set.
     *
     * @see <a href="https://www.ietf.org/rfc/rfc3986.txt">RFC 3986, appendix A</a>
     */
    protected boolean isPchar(int c) {
      return (isUnreserved(c) || isSubDelimiter(c) || ':' == c || '@' == c);
    }
  }
}
