package com.healthos.healthos.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Postgres refuses the null character in text, wherever it came from (pasted text, a request, an AI answer). */
@Converter(autoApply = true)
public class TextConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String text) {
        return text == null ? null : text.replace("\0", "");
    }

    @Override
    public String convertToEntityAttribute(String text) {
        return text;
    }
}
