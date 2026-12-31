package td.insta.pfe.sujet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.similarite.MesureSimilarite;
import td.insta.pfe.similarite.MotsAffiches;
import td.insta.pfe.similarite.Ressemblance;
import td.insta.pfe.similarite.TexteSujet;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.sujet.ImportSujetsService.SujetLu;
import td.insta.pfe.sujet.SujetsProchesDtos.Comparaison;
import td.insta.pfe.sujet.SujetsProchesDtos.Groupe;
import td.insta.pfe.sujet.SujetsProchesDtos.LigneComparee;
import td.insta.pfe.sujet.SujetsProchesDtos.NombreProches;
import td.insta.pfe.sujet.SujetsProchesDtos.Situation;
import td.insta.pfe.sujet.SujetsProchesDtos.SujetProche;

/**
 * Signale au responsable les sujets qui ressemblent à celui qu'il examine (US-57, BF-31) : ceux des années
 * passées, ceux de l'année active et, à l'import, les autres lignes du fichier. Le calcul est fait à la demande,
 * à part de la décision : s'il échoue, valider reste possible.
 */
@Service
@Transactional(readOnly = true)
public class SujetsProchesService {

    /** Assez pour comparer ; au-delà, seul leur nombre est donné. */
    static final int MAX_ENVOYES = 20;

    private final SujetRepository sujets;
    private final PerimetreResponsable perimetres;
    private final ProjetRepository projets;
    private final MesureSimilarite mesure;
    private final SeuilRessemblanceService seuil;

    public SujetsProchesService(SujetRepository sujets, PerimetreResponsable perimetres, ProjetRepository projets,
            MesureSimilarite mesure, SeuilRessemblanceService seuil) {
        this.sujets = sujets;
        this.perimetres = perimetres;
        this.projets = projets;
        this.mesure = mesure;
        this.seuil = seuil;
    }

    /** Pour un sujet que ce responsable peut encore valider ou refuser. */
    public Comparaison duSujet(Long id, Long responsableId) {
        Sujet sujet = sujets.aValider(responsableId).stream().filter(s -> s.getId().equals(id)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Ce sujet n'attend pas votre décision."));
        return references(responsableId, sujet.getAnnee(), List.of()).comparer(texte(sujet));
    }

    public List<NombreProches> nombres(Long responsableId) {
        List<Sujet> aValider = sujets.aValider(responsableId);
        if (aValider.isEmpty()) {
            return List.of();
        }
        References references = references(responsableId, aValider.getFirst().getAnnee(), List.of());
        return aValider.stream().map(s -> new NombreProches(s.getId(), references.comparer(texte(s)).total()))
                .filter(n -> n.nombre() > 0).toList();
    }

    /** Pour chaque ligne d'un fichier Excel ; celles qui ne ressemblent à rien n'y sont pas. */
    public List<LigneComparee> desLignes(List<SujetLu> lignes, Long responsableId) {
        References references = references(responsableId, perimetres.de(responsableId).annee(), lignes);
        return lignes.stream().map(l -> new LigneComparee(l.ligne(), references.comparer(l.texte())))
                .filter(l -> l.comparaison().total() > 0).toList();
    }

    static TexteSujet texte(int ligne, Sujet.Contenu contenu) {
        return new TexteSujet("ligne:" + ligne, contenu.titre(), contenu.description(), contenu.objectifs());
    }

    private static TexteSujet texte(Sujet s) {
        return new TexteSujet("sujet:" + s.getId(), s.getTitre(), s.getDescription(), s.getObjectifs());
    }

    private References references(Long responsableId, AnneeUniversitaire active, List<SujetLu> lignes) {
        Set<Long> realises = projets.sujetsRealises();
        List<TexteSujet> textes = new ArrayList<>();
        Map<String, SujetProche> parCle = new HashMap<>();
        for (Sujet s : sujets.aComparer(responsableId, active.getDateDebut())) {
            TexteSujet t = texte(s);
            textes.add(t);
            parCle.put(t.cle(), new SujetProche(s.getId(), null, s.getTitre(), s.getAnnee().getLibelle(),
                    s.getFilieres().stream().map(Filiere::getCode).sorted().toList(),
                    situation(s, realises.contains(s.getId())), List.of()));
        }
        for (SujetLu l : lignes) {
            textes.add(l.texte());
            parCle.put(l.texte().cle(), new SujetProche(null, l.ligne(), l.titre(), active.getLibelle(),
                    l.filieres(), Situation.MEME_FICHIER, List.of()));
        }
        return new References(mesure.indexer(textes), parCle, seuil.enVigueur() / 100.0);
    }

    private static Situation situation(Sujet s, boolean realise) {
        if (!s.getAnnee().isActive()) {
            return realise ? Situation.REALISE : Situation.JAMAIS_REALISE;
        }
        if (realise) {
            return Situation.ATTRIBUE;
        }
        return s.getStatut() == StatutSujet.SOUMIS ? Situation.EN_ATTENTE : Situation.PROPOSE;
    }

    private record References(MesureSimilarite.Index index, Map<String, SujetProche> parCle, double seuil) {

        Comparaison comparer(TexteSujet sujet) {
            List<SujetProche> passes = new ArrayList<>();
            List<SujetProche> annee = new ArrayList<>();
            List<SujetProche> fichier = new ArrayList<>();
            for (Ressemblance r : index.comparer(sujet)) {
                if (r.score() < seuil) {
                    break; // la suite est moins proche encore
                }
                SujetProche p = parCle.get(r.reference().cle());
                List<SujetProche> groupe = switch (p.situation()) {
                    case REALISE, JAMAIS_REALISE -> passes;
                    case MEME_FICHIER -> fichier;
                    default -> annee;
                };
                groupe.add(new SujetProche(p.id(), p.ligne(), p.titre(), p.annee(), p.filieres(), p.situation(),
                        groupe.size() < MAX_ENVOYES ? MotsAffiches.de(r) : List.of()));
            }
            return new Comparaison(groupe(passes), groupe(annee), groupe(fichier));
        }

        private static Groupe groupe(List<SujetProche> proches) {
            return new Groupe(proches.size(), proches.stream().limit(MAX_ENVOYES).toList());
        }
    }
}
