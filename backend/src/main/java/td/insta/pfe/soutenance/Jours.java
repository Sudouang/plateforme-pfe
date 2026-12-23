package td.insta.pfe.soutenance;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Jours de la semaine retenus pour les soutenances (US-39), enregistrés en texte :
 * {@code MONDAY,TUESDAY,…}, dans l'ordre de la semaine.
 */
@Converter
public class Jours implements AttributeConverter<Set<DayOfWeek>, String> {

    @Override
    public String convertToDatabaseColumn(Set<DayOfWeek> jours) {
        return EnumSet.copyOf(jours).stream().map(DayOfWeek::name).collect(Collectors.joining(","));
    }

    @Override
    public Set<DayOfWeek> convertToEntityAttribute(String texte) {
        EnumSet<DayOfWeek> jours = EnumSet.noneOf(DayOfWeek.class);
        Arrays.stream(texte.split(",")).filter(j -> !j.isBlank()).map(DayOfWeek::valueOf).forEach(jours::add);
        return jours;
    }
}
