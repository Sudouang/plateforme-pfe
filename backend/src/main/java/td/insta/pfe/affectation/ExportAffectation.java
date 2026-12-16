package td.insta.pfe.affectation;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.affectation.AffectationDtos.Etudiant;
import td.insta.pfe.affectation.AffectationDtos.LigneAffectation;
import td.insta.pfe.affectation.AffectationDtos.ResultatAffectation;
import td.insta.pfe.affectation.AffectationDtos.SansVoeux;
import td.insta.pfe.structure.PerimetreFilieres;

/**
 * Export CSV du résultat de l'affectation d'une filière (US-25) : une ligne par étudiant, au format
 * des tableurs français (point-virgule, virgule décimale, UTF-8 avec BOM pour Excel).
 */
@Service
@Transactional(readOnly = true)
public class ExportAffectation {

    static final String ENTETE = "Ordre;Matricule;Étudiant;Binôme avec;Moyenne;Sujet;Encadrant;Entreprise;"
            + "Vœu obtenu;Ajusté";

    /** Fichier à télécharger : son nom et son contenu. */
    public record FichierCsv(String nom, byte[] contenu) {
    }

    private final AffectationService affectation;
    private final PerimetreFilieres perimetre;

    public ExportAffectation(AffectationService affectation, PerimetreFilieres perimetre) {
        this.affectation = affectation;
        this.perimetre = perimetre;
    }

    public FichierCsv csv(Long utilisateurId, Long filiereId) {
        ResultatAffectation r = affectation.resultat(perimetre.filiere(utilisateurId, filiereId),
                affectation.anneeActive());
        if (r.lancement() == null) {
            throw AffectationService.conflit("L'affectation de " + r.code() + " n'est pas encore lancée : "
                    + "rien à exporter.");
        }
        StringBuilder csv = new StringBuilder("﻿").append(ENTETE).append("\r\n");
        for (LigneAffectation l : r.lignes()) {
            for (Etudiant e : l.membres()) {
                ligne(csv, String.valueOf(l.ordre()), e, camarade(l.membres(), e), moyenne(l.moyenne()),
                        l.sujet() == null ? "" : l.sujet().titre(), l.sujet() == null ? "" : l.sujet().encadrant(),
                        l.sujet() == null || l.sujet().entreprise() == null ? "" : l.sujet().entreprise(),
                        voeu(l), l.manuel() ? "Oui" : "Non");
            }
        }
        for (SansVoeux s : r.sansVoeux()) {
            for (Etudiant e : s.membres()) {
                ligne(csv, "", e, camarade(s.membres(), e), "", "", "", "", "Sans vœux", "Non");
            }
        }
        return new FichierCsv("affectation-" + r.code() + "-" + r.annee() + ".csv",
                csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void ligne(StringBuilder csv, String ordre, Etudiant e, String camarade, String... suite) {
        csv.append(Stream.concat(Stream.of(ordre, e.matricule() == null ? "" : e.matricule(), e.nom(), camarade),
                Stream.of(suite)).map(ExportAffectation::cellule).collect(Collectors.joining(";"))).append("\r\n");
    }

    /** Ce que le groupe a obtenu au regard de ses vœux. */
    static String voeu(LigneAffectation l) {
        if (l.sujet() == null) {
            return l.sansVoeux() ? "Sans vœux" : "Aucun sujet";
        }
        if (l.rangVoeu() != null) {
            return (l.rangVoeu() == 1 ? "1er" : l.rangVoeu() + "e") + " sur " + l.nbVoeux();
        }
        return l.sansVoeux() ? "Sans vœux" : "Hors vœux";
    }

    private static String camarade(List<Etudiant> membres, Etudiant e) {
        return membres.stream().filter(m -> m != e).map(Etudiant::nom).findFirst().orElse("");
    }

    /** « 14,25 », « 13,125 » : au moins deux décimales, virgule française. */
    static String moyenne(BigDecimal m) {
        if (m == null) {
            return "";
        }
        BigDecimal v = m.stripTrailingZeros();
        return (v.scale() < 2 ? v.setScale(2) : v).toPlainString().replace('.', ',');
    }

    /**
     * Cellule CSV : entre guillemets si elle contient un séparateur ; précédée d'une apostrophe si
     * elle commence comme une formule, pour qu'un tableur ne l'exécute pas.
     */
    static String cellule(String texte) {
        String t = texte;
        if (!t.isEmpty() && "=+-@\t\r".indexOf(t.charAt(0)) >= 0) {
            t = "'" + t;
        }
        if (t.contains(";") || t.contains("\"") || t.contains("\n") || t.contains("\r")) {
            t = "\"" + t.replace("\"", "\"\"") + "\"";
        }
        return t;
    }
}
