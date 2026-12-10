package vn.hrmpig.shared.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * JPA converter that stores a {@code String} attribute encrypted in a {@code bytea} column. Use
 * with {@code @Convert(converter = EncryptedStringConverter.class)}; Hibernate obtains it from
 * Spring's bean container, so the cipher is injected.
 */
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, byte[]> {

  private final FieldCipher cipher;

  /**
   * Created by Hibernate through Spring.
   *
   * @param cipher the field cipher
   */
  public EncryptedStringConverter(FieldCipher cipher) {
    this.cipher = cipher;
  }

  @Override
  public byte[] convertToDatabaseColumn(String attribute) {
    return cipher.encrypt(attribute);
  }

  @Override
  public String convertToEntityAttribute(byte[] dbData) {
    return cipher.decrypt(dbData);
  }
}
