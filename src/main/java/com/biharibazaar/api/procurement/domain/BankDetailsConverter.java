package com.biharibazaar.api.procurement.domain;

import com.biharibazaar.api.common.crypto.FieldEncryptor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

/**
 * Stores {@link BankDetails} as AES-256-GCM encrypted JSON. Hibernate obtains this converter from the
 * Spring context, so the key is injected from configuration (DATA_ENCRYPTION_KEY).
 */
@Component
@Converter
public class BankDetailsConverter implements AttributeConverter<BankDetails, String> {

    private final FieldEncryptor encryptor;
    private final ObjectMapper objectMapper;

    public BankDetailsConverter(FieldEncryptor encryptor, ObjectMapper objectMapper) {
        this.encryptor = encryptor;
        this.objectMapper = objectMapper;
    }

    @Override
    public String convertToDatabaseColumn(BankDetails attribute) {
        if (attribute == null) {
            return null;
        }
        try {
            return encryptor.encrypt(objectMapper.writeValueAsString(attribute));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise bank details", ex);
        }
    }

    @Override
    public BankDetails convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        try {
            return objectMapper.readValue(encryptor.decrypt(dbData), BankDetails.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not read bank details", ex);
        }
    }
}
