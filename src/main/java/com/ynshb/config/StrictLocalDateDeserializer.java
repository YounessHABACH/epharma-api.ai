package com.ynshb.config;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

/**
 * Reads a date only from a {@code YYYY-MM-DD} string that names an existing day. The default
 * deserializer also accepts numbers, arrays and date-times.
 */
public class StrictLocalDateDeserializer extends StdScalarDeserializer<LocalDate> {

    private static final Pattern DATE_FORMAT = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private static final String ERROR_MESSAGE = "Expected an existing date as YYYY-MM-DD";

    /** Creates the deserializer. */
    public StrictLocalDateDeserializer() {
        super(LocalDate.class);
    }

    /**
     * Reads one date.
     *
     * @param parser  parser positioned on the value
     * @param context context used to report a rejected value
     * @return the date
     * @throws JacksonException if the value is not an existing date in the expected format
     */
    @Override
    public LocalDate deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
        if (!parser.hasToken(JsonToken.VALUE_STRING) || !DATE_FORMAT.matcher(parser.getString()).matches()) {
            return context.reportInputMismatch(LocalDate.class, ERROR_MESSAGE);
        }
        try {
            return LocalDate.parse(parser.getString());
        } catch (DateTimeParseException exception) {
            return context.reportInputMismatch(LocalDate.class, ERROR_MESSAGE);
        }
    }
}
