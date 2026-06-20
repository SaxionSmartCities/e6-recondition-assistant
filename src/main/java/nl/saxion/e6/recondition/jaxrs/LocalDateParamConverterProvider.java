package nl.saxion.e6.recondition.jaxrs;

import jakarta.ws.rs.ext.ParamConverter;
import jakarta.ws.rs.ext.ParamConverterProvider;
import jakarta.ws.rs.ext.Provider;

import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Enables LocalDate to be used as a QueryParam.
 */
@Provider
public class LocalDateParamConverterProvider implements ParamConverterProvider {
    @SuppressWarnings("unchecked")
	@Override public <T> ParamConverter<T> getConverter(Class<T> rawType, Type genericType, Annotation[] annotations) {

        if (!rawType.isAssignableFrom(LocalDate.class)) {
            return null;
        }
		return (ParamConverter<T>) new LocalDateConverter();
    }
    
    public static class LocalDateConverter implements ParamConverter<LocalDate> {
    	@Override
		public LocalDate fromString(String dateString) {
    	    return dateString != null ? LocalDate.parse(dateString) : null;
    	}

    	@Override
		public String toString(LocalDate value) {
    	    return value.format(DateTimeFormatter.ISO_LOCAL_DATE);
    	}
    }
}