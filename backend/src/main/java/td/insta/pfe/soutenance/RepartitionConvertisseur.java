package td.insta.pfe.soutenance;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Enregistre une {@link Repartition} dans une seule colonne texte (US-43). */
@Converter
public class RepartitionConvertisseur implements AttributeConverter<Repartition, String> {

    @Override
    public String convertToDatabaseColumn(Repartition repartition) {
        return repartition == null ? null : repartition.encoder();
    }

    @Override
    public Repartition convertToEntityAttribute(String texte) {
        return texte == null ? null : Repartition.decoder(texte);
    }
}
